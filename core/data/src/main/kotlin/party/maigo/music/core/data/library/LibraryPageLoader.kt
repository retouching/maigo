package party.maigo.music.core.data.library

import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.Clock
import party.maigo.music.core.common.map
import party.maigo.music.core.data.catalog.CatalogMapper
import party.maigo.music.core.data.favorites.OutboxFlusher
import party.maigo.music.core.data.refresh.Fetched
import party.maigo.music.core.data.refresh.PageRefresher
import party.maigo.music.core.data.search.toWrite
import party.maigo.music.core.database.dao.LibraryDao
import party.maigo.music.core.database.dao.LibraryRows
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.network.CatalogKind
import party.maigo.music.core.network.MusicProvider
import party.maigo.music.core.network.opensubsonic.dto.SongDto

/**
 * Loads one part of a library list from the server and writes it into Room, through [PageRefresher] (one series at a
 * time per key, reachability, rejected credentials, offline). [OutboxFlusher.settled] is read before the call and in
 * the write: when it moved, the answer may predate a favorite the server took, so the part is written but its page
 * left stale (`LibraryDao.writePage` with `fresh = false`).
 */
internal class LibraryPageLoader(
    private val dao: LibraryDao,
    private val provider: MusicProvider,
    private val refresher: PageRefresher,
    private val flusher: OutboxFlusher,
    clock: Clock
) {
    private val mapper = CatalogMapper(clock)

    /** One answer: how many items the server gave, whether it has no more, and the rows to write at a time. */
    private class Answer(
        val count: Int,
        val ended: Boolean,
        val settledBefore: Long,
        val rows: (fetchedAt: Long) -> LibraryRows
    )

    /** Where the next part of [key] starts in the list. */
    suspend fun nextPosition(serverId: String, key: String): Int = dao.entryCount(serverId, key)

    /** Makes [keys] load again from their start, keeping their rows until then. */
    suspend fun restart(serverId: String, keys: List<String>) {
        if (keys.isNotEmpty()) dao.restartParts(serverId, keys)
    }

    /**
     * Loads [size] items of [part] from the server [offset] and writes them from [position] (0 replaces the part).
     * A call that answers whole always starts at 0. Succeeds with true when the part has no more.
     */
    suspend fun load(serverId: String, part: SourcePart, offset: Int, position: Int, size: Int): AppResult<Boolean> {
        val from = if (part.call.paged) offset else 0
        val at = if (part.call.paged) position else 0
        var ended = false
        val result = refresher.refresh(
            serverId = serverId,
            key = part.key,
            force = true,
            fetch = { credentials ->
                val settledBefore = flusher.settled()
                Fetched.of(call(credentials, serverId, part.call, from, size, settledBefore))
            },
            write = { answer, now ->
                val written = dao.writePage(
                    serverId = serverId,
                    key = part.key,
                    rows = answer.rows(now),
                    position = at,
                    nextOffset = from + answer.count,
                    endReached = answer.ended,
                    fetchedAt = now,
                    fresh = flusher.settled() == answer.settledBefore,
                    clearsStars = part.clearsStars
                )
                ended = written && answer.ended
            }
        )
        return result.map { ended }
    }

    @Suppress("LongParameterList") // the call, where it starts, and what the answer carries along
    private suspend fun call(
        credentials: ServerCredentials,
        serverId: String,
        call: SourceCall,
        offset: Int,
        size: Int,
        settledBefore: Long
    ): AppResult<Answer> {
        fun songs(list: List<SongDto>, ended: Boolean) = Answer(list.size, ended, settledBefore) { now ->
            LibraryRows.Tracks(list.map { mapper.song(serverId, it, now).toWrite() })
        }
        return when (call) {
            is SourceCall.AlbumList -> provider.albumList(credentials, call.query, size, offset).map { albums ->
                Answer(albums.size, albums.size < size, settledBefore) { now ->
                    LibraryRows.Albums(albums.map { mapper.album(serverId, it, now).toWrite() })
                }
            }
            is SourceCall.SongsByGenre ->
                provider.songsByGenre(credentials, call.genre, size, offset).map { songs(it, it.size < size) }
            SourceCall.AllSongs ->
                provider.searchPage(credentials, CatalogKind.Song, offset, size).map {
                    songs(
                        it.songs,
                        it.songs.size < size
                    )
                }
            SourceCall.StarredSongs -> provider.starred(credentials).map { songs(it.song, ended = true) }
            SourceCall.Artists -> provider.artists(credentials).map { artists ->
                Answer(artists.size, ended = true, settledBefore) { now ->
                    LibraryRows.Artists(artists.map { mapper.artist(serverId, it, now) })
                }
            }
            SourceCall.Playlists -> provider.playlists(credentials).map { playlists ->
                Answer(playlists.size, ended = true, settledBefore) { now ->
                    LibraryRows.Playlists(playlists.map { mapper.playlist(serverId, it, now) }, complete = true)
                }
            }
        }
    }
}
