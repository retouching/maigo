package party.maigo.music.core.database.dao

import androidx.paging.PagingSource
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.PageEntryEntity
import party.maigo.music.core.database.entity.PageFetchEntity
import party.maigo.music.core.database.entity.PageKey
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.entity.TrackGenreEntity
import party.maigo.music.core.database.library.LibraryQuery

/** One album row of the library, with its first album artist ([artistId], null when unknown). */
data class LibraryAlbumRow(
    val id: String,
    val name: String,
    @ColumnInfo(name = "display_artist") val displayArtist: String,
    val year: Int?,
    @ColumnInfo(name = "cover_art_id") val coverArtId: String?,
    @ColumnInfo(name = "starred_at") val starredAt: Long?,
    @ColumnInfo(name = "artist_id") val artistId: String?
)

/** One artist row of the library. */
data class LibraryArtistRow(
    val id: String,
    val name: String,
    @ColumnInfo(name = "album_count") val albumCount: Int,
    @ColumnInfo(name = "cover_art_id") val coverArtId: String?,
    @ColumnInfo(name = "starred_at") val starredAt: Long?
)

/** One playlist row of the library. [ownerName] is a server account name: never log it. */
data class LibraryPlaylistRow(
    val id: String,
    val name: String,
    @ColumnInfo(name = "owner_name") val ownerName: String?,
    @ColumnInfo(name = "song_count") val songCount: Int,
    @ColumnInfo(name = "cover_art_id") val coverArtId: String?
)

/**
 * One track row of the library. [coverArtId] falls back to its album's cover. [artistIds] holds the artist links in
 * an encoded text: read it with [LibraryDao.artistIdsOf].
 */
data class LibraryTrackRow(
    val id: String,
    val title: String,
    @ColumnInfo(name = "display_artist") val displayArtist: String,
    @ColumnInfo(name = "album_id") val albumId: String?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    val year: Int?,
    @ColumnInfo(name = "cover_art_id") val coverArtId: String?,
    @ColumnInfo(name = "starred_at") val starredAt: Long?,
    @ColumnInfo(name = "artist_ids") val artistIds: String?
)

/** The rows of one part of a library list, written with their page entries. */
sealed interface LibraryRows {
    /** The ids the page lists, in the server's order. */
    val ids: List<String>

    class Albums(val albums: List<AlbumWrite>) : LibraryRows {
        override val ids get() = albums.map { it.album.id }
    }

    class Artists(val artists: List<ArtistEntity>) : LibraryRows {
        override val ids get() = artists.map { it.id }
    }

    /** [complete] when the answer is every playlist of the account: the others are deleted. */
    class Playlists(val playlists: List<PlaylistEntity>, val complete: Boolean) : LibraryRows {
        override val ids get() = playlists.map { it.id }
    }

    class Tracks(val tracks: List<TrackWrite>) : LibraryRows {
        override val ids get() = tracks.map { it.track.id }
    }
}

/**
 * The library lists: paging sources built by `LibraryQueryBuilder`, their counts, the genres, and the writes of the
 * parts a `RemoteMediator` loads (`page_fetches` / `page_entries` keys `library:...`).
 *
 * [writePage] writes the rows, the entries and the stamp in one transaction, then the pending favorites of the
 * `outbox` again ([PendingStars]). Genre rows from links are inserted when missing and never replaced, so the
 * `getGenres` counters stay. Its row and link writing mirrors `DetailDao` and `SearchRowsDao`: change the three
 * together.
 */
@Suppress("TooManyFunctions") // one Room DAO, with one statement per table and list
@Dao
abstract class LibraryDao : CatalogRowsWriter() {
    /** The database generation: a holder-bound DAO changes it after a reset, so pagers are built again. */
    open fun observeGeneration(): Flow<Long> = flowOf(0L)

    open fun albums(query: LibraryQuery): PagingSource<Int, LibraryAlbumRow> = albumSource(query.toRoom())

    open fun artists(query: LibraryQuery): PagingSource<Int, LibraryArtistRow> = artistSource(query.toRoom())

    open fun playlists(query: LibraryQuery): PagingSource<Int, LibraryPlaylistRow> = playlistSource(query.toRoom())

    open fun tracks(query: LibraryQuery): PagingSource<Int, LibraryTrackRow> = trackSource(query.toRoom())

    /** The value of a `LibraryQueryBuilder.count` statement, again after each write to a table it reads. */
    open fun observeCount(query: LibraryQuery): Flow<Int> = countFlow(query.toRoom()).distinctUntilChanged()

    /** The genres of [serverId], most albums first, then by name. */
    @Query("SELECT * FROM genres WHERE server_id = :serverId ORDER BY album_count DESC, id")
    abstract fun observeGenres(serverId: String): Flow<List<GenreEntity>>

    /** True once one of [keys] was fetched to its end with no entry: the server has nothing to list. */
    open fun observeIsEmpty(serverId: String, keys: List<String>): Flow<Boolean> =
        isEmptyFlow(serverId, keys).distinctUntilChanged()

    /** True once one of [keys] has a fetch stamp (stale or not). */
    open fun observeAnyFetched(serverId: String, keys: List<String>): Flow<Boolean> =
        anyFetchedFlow(serverId, keys).distinctUntilChanged()

    /** True once every one of [keys] was loaded to its end. */
    open fun observeComplete(serverId: String, keys: List<String>): Flow<Boolean> {
        val wanted = keys.distinct()
        return endedCountFlow(serverId, wanted).map { it == wanted.size }.distinctUntilChanged()
    }

    @Query("SELECT item_id FROM page_entries WHERE server_id = :serverId AND page_key = :key ORDER BY position")
    abstract suspend fun entryIds(serverId: String, key: String): List<String>

    /** How many entries [key] has: the position its next part starts at. */
    @Query("SELECT COUNT(*) FROM page_entries WHERE server_id = :serverId AND page_key = :key")
    abstract suspend fun entryCount(serverId: String, key: String): Int

    /** Makes [keys] load again from their start (their entries stay until the new first part replaces them). */
    @Query(
        "UPDATE page_fetches SET next_offset = 0, end_reached = 0 WHERE server_id = :serverId AND page_key IN (:keys)"
    )
    abstract suspend fun restartParts(serverId: String, keys: List<String>)

    /** Writes the `getGenres` answer with its counters and stamps [PageKey.GENRES], in one transaction. */
    @Transaction
    open suspend fun writeGenres(serverId: String, genres: List<GenreEntity>, fetchedAt: Long) {
        upsertGenres(genres)
        upsertFetch(PageFetchEntity(serverId, PageKey.GENRES, fetchedAt, nextOffset = 0, endReached = true))
    }

    /**
     * Writes one part of [key] in one transaction: the rows and links of [rows], then the entries and the stamp.
     *
     * At [position] 0 the entries of [key] are replaced and the page stamped [fetchedAt]. Further on, the entries
     * from [position] are replaced, an id already listed before [position] is skipped (the server's list may shift
     * between two calls, and a list never shows an item twice), and the stamp keeps its time; such a part returns
     * false and writes nothing when [key] has no first part (cleared meanwhile). When not [fresh] (the answer may
     * predate a favorite the server took), the stamp is set to 0 so the next open loads again.
     *
     * [clearsStars]: [key] lists every favorite of its kind (`getStarred2` songs, the `starred` albums). Its last part
     * ([endReached]), when [fresh], clears the star of every row of that kind it does not list, as the favorites
     * refresh does; the pending stars of the `outbox` are applied after it, so none is lost.
     */
    @Suppress("LongParameterList") // the key, its rows, where they start, the three fetch columns and the star rule
    @Transaction
    open suspend fun writePage(
        serverId: String,
        key: String,
        rows: LibraryRows,
        position: Int,
        nextOffset: Int,
        endReached: Boolean,
        fetchedAt: Long,
        fresh: Boolean = true,
        clearsStars: Boolean = false
    ): Boolean {
        require(position >= 0) { "A part starts at position 0 or later" }
        if (position > 0 && fetchOf(serverId, key) == null) return false
        writeRows(serverId, rows)
        val ids = rows.ids.distinct()
        deleteEntriesFrom(serverId, key, position)
        if (position == 0) {
            upsertEntries(ids.mapIndexed { index, id -> PageEntryEntity(serverId, key, index, id) })
            upsertFetch(PageFetchEntity(serverId, key, if (fresh) fetchedAt else 0L, nextOffset, endReached))
        } else {
            val listed = ids.chunked(CHUNK).flatMap { listedBefore(serverId, key, position, it) }.toSet()
            val added = ids.filterNot { it in listed }
            upsertEntries(added.mapIndexed { index, id -> PageEntryEntity(serverId, key, position + index, id) })
            updateFetch(serverId, key, nextOffset, endReached)
            if (!fresh) markStale(serverId, key)
        }
        if (clearsStars && fresh && endReached) {
            when (rows) {
                is LibraryRows.Albums -> unstarUnlistedAlbums(serverId, key)
                is LibraryRows.Tracks -> unstarUnlistedTracks(serverId, key)
                is LibraryRows.Artists, is LibraryRows.Playlists -> Unit
            }
        }
        applyPendingStars(serverId)
        return true
    }

    private suspend fun writeRows(serverId: String, rows: LibraryRows) {
        when (rows) {
            is LibraryRows.Albums -> writeAlbumRows(serverId, rows.albums.distinctBy { it.album.id })
            is LibraryRows.Artists -> upsertArtists(rows.artists.distinctBy { it.id })
            is LibraryRows.Playlists -> {
                upsertPlaylists(rows.playlists.distinctBy { it.id })
                if (rows.complete) {
                    val kept = rows.ids.toSet()
                    storedPlaylistIds(serverId).filterNot { it in kept }.chunked(CHUNK).forEach {
                        deletePlaylists(serverId, it)
                    }
                }
            }
            is LibraryRows.Tracks -> writeTrackRows(serverId, rows.tracks.distinctBy { it.track.id })
        }
    }

    @RawQuery(
        observedEntities = [
            AlbumEntity::class,
            AlbumArtistEntity::class,
            AlbumGenreEntity::class,
            PageEntryEntity::class
        ]
    )
    protected abstract fun albumSource(query: SupportSQLiteQuery): PagingSource<Int, LibraryAlbumRow>

    @RawQuery(
        observedEntities = [
            ArtistEntity::class,
            AlbumArtistEntity::class,
            AlbumGenreEntity::class,
            PageEntryEntity::class
        ]
    )
    protected abstract fun artistSource(query: SupportSQLiteQuery): PagingSource<Int, LibraryArtistRow>

    @RawQuery(observedEntities = [PlaylistEntity::class, PageEntryEntity::class])
    protected abstract fun playlistSource(query: SupportSQLiteQuery): PagingSource<Int, LibraryPlaylistRow>

    @RawQuery(
        observedEntities = [
            TrackEntity::class,
            TrackArtistEntity::class,
            TrackGenreEntity::class,
            AlbumEntity::class,
            PageEntryEntity::class
        ]
    )
    protected abstract fun trackSource(query: SupportSQLiteQuery): PagingSource<Int, LibraryTrackRow>

    @RawQuery(
        observedEntities = [
            AlbumEntity::class,
            ArtistEntity::class,
            PlaylistEntity::class,
            TrackEntity::class,
            AlbumArtistEntity::class,
            AlbumGenreEntity::class,
            TrackGenreEntity::class,
            PageEntryEntity::class
        ]
    )
    protected abstract fun countFlow(query: SupportSQLiteQuery): Flow<Int>

    @Query(
        "SELECT EXISTS(SELECT 1 FROM page_fetches AS f WHERE f.server_id = :serverId AND f.page_key IN (:keys) " +
            "AND f.end_reached = 1 AND NOT EXISTS (SELECT 1 FROM page_entries AS e " +
            "WHERE e.server_id = f.server_id AND e.page_key = f.page_key))"
    )
    protected abstract fun isEmptyFlow(serverId: String, keys: List<String>): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM page_fetches WHERE server_id = :serverId AND page_key IN (:keys))")
    protected abstract fun anyFetchedFlow(serverId: String, keys: List<String>): Flow<Boolean>

    @Query("SELECT COUNT(*) FROM page_fetches WHERE server_id = :serverId AND page_key IN (:keys) AND end_reached = 1")
    protected abstract fun endedCountFlow(serverId: String, keys: List<String>): Flow<Int>

    @Query(
        "UPDATE albums SET starred_at = NULL WHERE server_id = :serverId AND starred_at IS NOT NULL AND id NOT IN (" +
            "SELECT item_id FROM page_entries WHERE server_id = :serverId AND page_key = :key)"
    )
    protected abstract suspend fun unstarUnlistedAlbums(serverId: String, key: String)

    @Query(
        "UPDATE tracks SET starred_at = NULL WHERE server_id = :serverId AND starred_at IS NOT NULL AND id NOT IN (" +
            "SELECT item_id FROM page_entries WHERE server_id = :serverId AND page_key = :key)"
    )
    protected abstract suspend fun unstarUnlistedTracks(serverId: String, key: String)

    @Query("SELECT * FROM page_fetches WHERE server_id = :serverId AND page_key = :key")
    protected abstract suspend fun fetchOf(serverId: String, key: String): PageFetchEntity?

    @Query(
        "SELECT item_id FROM page_entries WHERE server_id = :serverId AND page_key = :key AND position < :position " +
            "AND item_id IN (:ids)"
    )
    protected abstract suspend fun listedBefore(
        serverId: String,
        key: String,
        position: Int,
        ids: List<String>
    ): List<String>

    @Query("DELETE FROM page_entries WHERE server_id = :serverId AND page_key = :key AND position >= :from")
    protected abstract suspend fun deleteEntriesFrom(serverId: String, key: String, from: Int)

    @Upsert
    protected abstract suspend fun upsertEntries(entries: List<PageEntryEntity>)

    @Upsert
    protected abstract suspend fun upsertFetch(fetch: PageFetchEntity)

    @Query(
        "UPDATE page_fetches SET next_offset = :nextOffset, end_reached = :endReached " +
            "WHERE server_id = :serverId AND page_key = :key"
    )
    protected abstract suspend fun updateFetch(serverId: String, key: String, nextOffset: Int, endReached: Boolean)

    @Query("UPDATE page_fetches SET fetched_at = 0 WHERE server_id = :serverId AND page_key = :key")
    protected abstract suspend fun markStale(serverId: String, key: String)

    @Upsert
    protected abstract suspend fun upsertGenres(genres: List<GenreEntity>)

    @Upsert
    protected abstract suspend fun upsertPlaylists(playlists: List<PlaylistEntity>)

    @Query("SELECT id FROM playlists WHERE server_id = :serverId")
    protected abstract suspend fun storedPlaylistIds(serverId: String): List<String>

    @Query("DELETE FROM playlists WHERE server_id = :serverId AND id IN (:ids)")
    protected abstract suspend fun deletePlaylists(serverId: String, ids: List<String>)

    companion object {
        /** Width of the position written before each id of [LibraryTrackRow.artistIds]. */
        private const val POSITION_WIDTH = 5
        private const val SEPARATOR = '\u001F'

        /**
         * The artist ids of [LibraryTrackRow.artistIds], in link order. SQLite's `group_concat` does not promise an
         * order, so each id comes after its zero-padded position and the list is sorted here.
         */
        fun artistIdsOf(encoded: String?): List<String> =
            encoded?.split(SEPARATOR)?.filter { it.length > POSITION_WIDTH }?.sorted()?.map { it.drop(POSITION_WIDTH) }
                .orEmpty()
    }
}
