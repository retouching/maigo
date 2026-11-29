package party.maigo.music.core.data.detail

import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.Clock
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.common.map
import party.maigo.music.core.data.catalog.CatalogMapper
import party.maigo.music.core.data.catalog.MappedAlbum
import party.maigo.music.core.data.catalog.MappedTrack
import party.maigo.music.core.data.favorites.OutboxFlusher
import party.maigo.music.core.data.refresh.Fetched
import party.maigo.music.core.data.refresh.PageRefresher
import party.maigo.music.core.database.dao.AlbumWrite
import party.maigo.music.core.database.dao.DetailDao
import party.maigo.music.core.database.dao.TrackWrite
import party.maigo.music.core.database.entity.PageKey
import party.maigo.music.core.model.detail.AlbumDetail
import party.maigo.music.core.model.detail.ArtistDetail
import party.maigo.music.core.model.detail.PlaylistDetail
import party.maigo.music.core.network.MusicProvider
import party.maigo.music.core.network.opensubsonic.dto.AlbumWithSongsDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistWithAlbumsDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistWithEntriesDto
import party.maigo.music.core.network.opensubsonic.dto.SongDto

/**
 * Reads each page with one snapshot per change, so a refresh costs one read and an emission never mixes the state
 * before and after it. Each refresh reads [OutboxFlusher.settled] before the call and again in the write: when the
 * flusher settled a line meanwhile, the answer may predate a change the server took, so the rows are written but the
 * page is stamped stale (see `DetailDao`).
 */
class DefaultDetailRepository
@Suppress("LongParameterList")
@Inject
constructor(
    private val dao: DetailDao,
    private val provider: MusicProvider,
    private val refresher: PageRefresher,
    private val flusher: OutboxFlusher,
    private val clock: Clock,
    private val dispatchers: DispatcherProvider
) : DetailRepository {
    private val mapper = CatalogMapper(clock)

    /** What a call answered, and the flusher's [OutboxFlusher.settled] count read before it. */
    private class Fetch<out T>(val value: T, val settledBefore: Long)

    override fun observeAlbum(serverId: String, id: String): Flow<AlbumDetail?> =
        observe { dao.albumSnapshot(serverId, id)?.toDetail(serverId) }

    override fun observeArtist(serverId: String, id: String): Flow<ArtistDetail?> =
        observe { dao.artistSnapshot(serverId, id)?.toDetail(serverId) }

    override fun observePlaylist(serverId: String, id: String): Flow<PlaylistDetail?> =
        observe { dao.playlistSnapshot(serverId, id)?.toDetail(serverId) }

    private fun <T> observe(read: suspend () -> T): Flow<T> = dao.observeInvalidation()
        .conflate()
        .map { read() }
        .distinctUntilChanged()
        .flowOn(dispatchers.io)

    override suspend fun refreshAlbum(serverId: String, id: String, force: Boolean): AppResult<Unit> =
        refresher.refresh(
            serverId = serverId,
            key = PageKey.album(id),
            force = force,
            fetch = { credentials -> fetched { provider.album(credentials, id) } },
            write = { fetch, now ->
                val album: AlbumWithSongsDto = fetch.value
                dao.writeAlbum(
                    serverId = serverId,
                    album = mapper.album(serverId, album.toAlbumDto(), now).toWrite(),
                    tracks = album.song.map { mapper.song(serverId, it.inAlbum(album.id), now).toWrite() },
                    fetchedAt = now,
                    fresh = isFresh(fetch)
                )
            }
        )

    override suspend fun refreshArtist(serverId: String, id: String, force: Boolean): AppResult<Unit> =
        refresher.refresh(
            serverId = serverId,
            key = PageKey.artist(id),
            force = force,
            fetch = { credentials -> fetched { provider.artist(credentials, id) } },
            write = { fetch, now ->
                val artist: ArtistWithAlbumsDto = fetch.value
                dao.writeArtist(
                    serverId = serverId,
                    artist = mapper.artist(serverId, artist.toArtistDto(), now),
                    albums = artist.album.map { mapper.album(serverId, it, now).toWrite() },
                    fetchedAt = now,
                    fresh = isFresh(fetch)
                )
            }
        )

    override suspend fun refreshPlaylist(serverId: String, id: String, force: Boolean): AppResult<Unit> =
        refresher.refresh(
            serverId = serverId,
            key = PageKey.playlist(id),
            force = force,
            fetch = { credentials -> fetched { provider.playlist(credentials, id) } },
            write = { fetch, now ->
                val playlist: PlaylistWithEntriesDto = fetch.value
                dao.writePlaylist(
                    serverId = serverId,
                    playlist = mapper.playlist(serverId, playlist.toPlaylistDto(), now),
                    tracks = playlist.entry.map { mapper.song(serverId, it, now).toWrite() },
                    fetchedAt = now,
                    fresh = isFresh(fetch)
                )
            }
        )

    private suspend fun <T> fetched(call: suspend () -> AppResult<T>): Fetched<Fetch<T>> {
        val settledBefore = flusher.settled()
        return Fetched.of(call().map { Fetch(it, settledBefore) })
    }

    private fun isFresh(fetch: Fetch<*>) = flusher.settled() == fetch.settledBefore
}

private fun MappedAlbum.toWrite() = AlbumWrite(album, artists, genres, albumGenres)

private fun MappedTrack.toWrite() = TrackWrite(track, artists, genres, trackGenres)

/** A song of `getAlbum` that carries no album id still belongs to that album. */
private fun SongDto.inAlbum(albumId: String) = if (this.albumId == null) copy(albumId = albumId) else this

private fun ArtistWithAlbumsDto.toArtistDto() = ArtistDto(
    id = id,
    name = name,
    sortName = sortName,
    albumCount = albumCount,
    starred = starred,
    coverArt = coverArt,
    musicBrainzId = musicBrainzId
)

private fun PlaylistWithEntriesDto.toPlaylistDto() = PlaylistDto(
    id = id,
    name = name,
    owner = owner,
    public = public,
    songCount = songCount,
    duration = duration,
    changed = changed,
    created = created,
    coverArt = coverArt
)
