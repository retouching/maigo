package party.maigo.music.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.TrackEntity

/** The rows of the search hits, in no particular order. Ids with no row are missing. */
class SearchRows(val tracks: List<TrackEntity>, val albums: List<AlbumEntity>, val artists: List<ArtistEntity>)

/**
 * The rows behind the search results: a read of rows by id, one transaction, and the write of what `search3`
 * answered. A write never stamps `page_fetches`: no page is made of it. Like every write of server data it ends with
 * the pending favorites of the `outbox` applied again ([PendingStars]), and genre rows from links are inserted when
 * missing and never replaced, so the counters `getGenres` filled stay. A track written without an album keeps the one
 * it had.
 */
@Suppress("TooManyFunctions") // one Room DAO, with one statement per table
@Dao
abstract class SearchRowsDao : CatalogRowsWriter() {
    /** Emits now, then once per committed write to a table the results read, whatever the server. */
    open fun observeInvalidation(): Flow<Unit> = observeTables(SimpleSQLiteQuery("SELECT 1")).map { }

    @RawQuery(observedEntities = [TrackEntity::class, AlbumEntity::class, ArtistEntity::class])
    protected abstract fun observeTables(query: SupportSQLiteQuery): Flow<Int>

    /** The rows of [trackIds], [albumIds] and [artistIds] of [serverId], read in one transaction. */
    @Transaction
    open suspend fun rows(
        serverId: String,
        trackIds: List<String>,
        albumIds: List<String>,
        artistIds: List<String>
    ): SearchRows = SearchRows(
        tracks = trackIds.chunked(CHUNK).flatMap { tracksById(serverId, it) },
        albums = albumIds.chunked(CHUNK).flatMap { albumsById(serverId, it) },
        artists = artistIds.chunked(CHUNK).flatMap { artistsById(serverId, it) }
    )

    /** Writes the rows and links of one answer in one transaction, then applies the pending stars. */
    @Transaction
    open suspend fun write(
        serverId: String,
        artists: List<ArtistEntity>,
        albums: List<AlbumWrite>,
        tracks: List<TrackWrite>
    ) {
        upsertArtists(artists.distinctBy { it.id })
        writeAlbumRows(serverId, albums.distinctBy { it.album.id })
        writeTrackRows(serverId, tracks.distinctBy { it.track.id })
        applyPendingStars(serverId)
    }

    @Query("SELECT * FROM tracks WHERE server_id = :serverId AND id IN (:ids)")
    protected abstract suspend fun tracksById(serverId: String, ids: List<String>): List<TrackEntity>

    @Query("SELECT * FROM albums WHERE server_id = :serverId AND id IN (:ids)")
    protected abstract suspend fun albumsById(serverId: String, ids: List<String>): List<AlbumEntity>

    @Query("SELECT * FROM artists WHERE server_id = :serverId AND id IN (:ids)")
    protected abstract suspend fun artistsById(serverId: String, ids: List<String>): List<ArtistEntity>
}
