package party.maigo.music.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.entity.TrackGenreEntity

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
abstract class SearchRowsDao {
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
        val uniqueAlbums = albums.distinctBy { it.album.id }
        val uniqueTracks = tracks.distinctBy { it.track.id }
        upsertArtists(artists.distinctBy { it.id })
        upsertAlbums(uniqueAlbums.map { it.album })
        val known = uniqueTracks.filter { it.track.albumId == null }.map { it.track.id }
            .chunked(CHUNK).flatMap { knownAlbums(serverId, it) }.associate { it.id to it.albumId }
        upsertTracks(uniqueTracks.map { write -> write.track.let { it.copy(albumId = it.albumId ?: known[it.id]) } })
        insertGenres((uniqueAlbums.flatMap { it.genres } + uniqueTracks.flatMap { it.genres }).distinctBy { it.id })
        uniqueAlbums.map { it.album.id }.chunked(CHUNK).forEach { chunk ->
            deleteAlbumArtistsOf(serverId, chunk)
            deleteAlbumGenresOf(serverId, chunk)
        }
        uniqueTracks.map { it.track.id }.chunked(CHUNK).forEach { chunk ->
            deleteTrackArtistsOf(serverId, chunk)
            deleteTrackGenresOf(serverId, chunk)
        }
        insertAlbumArtists(uniqueAlbums.flatMap { it.artists }.distinct())
        insertAlbumGenres(uniqueAlbums.flatMap { it.albumGenres }.distinct())
        insertTrackArtists(uniqueTracks.flatMap { it.artists }.distinct())
        insertTrackGenres(uniqueTracks.flatMap { it.trackGenres }.distinct())
        applyPendingTrackStars(serverId)
        applyPendingAlbumStars(serverId)
        applyPendingArtistStars(serverId)
    }

    @Query("SELECT * FROM tracks WHERE server_id = :serverId AND id IN (:ids)")
    protected abstract suspend fun tracksById(serverId: String, ids: List<String>): List<TrackEntity>

    @Query("SELECT * FROM albums WHERE server_id = :serverId AND id IN (:ids)")
    protected abstract suspend fun albumsById(serverId: String, ids: List<String>): List<AlbumEntity>

    @Query("SELECT * FROM artists WHERE server_id = :serverId AND id IN (:ids)")
    protected abstract suspend fun artistsById(serverId: String, ids: List<String>): List<ArtistEntity>

    @Query("SELECT id, album_id FROM tracks WHERE server_id = :serverId AND id IN (:ids) AND album_id IS NOT NULL")
    protected abstract suspend fun knownAlbums(serverId: String, ids: List<String>): List<TrackAlbumRow>

    @Upsert
    protected abstract suspend fun upsertArtists(artists: List<ArtistEntity>)

    @Upsert
    protected abstract suspend fun upsertAlbums(albums: List<AlbumEntity>)

    @Upsert
    protected abstract suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertGenres(genres: List<GenreEntity>)

    @Insert
    protected abstract suspend fun insertAlbumArtists(links: List<AlbumArtistEntity>)

    @Insert
    protected abstract suspend fun insertAlbumGenres(links: List<AlbumGenreEntity>)

    @Insert
    protected abstract suspend fun insertTrackArtists(links: List<TrackArtistEntity>)

    @Insert
    protected abstract suspend fun insertTrackGenres(links: List<TrackGenreEntity>)

    @Query("DELETE FROM album_artists WHERE server_id = :serverId AND owner_id IN (:ownerIds)")
    protected abstract suspend fun deleteAlbumArtistsOf(serverId: String, ownerIds: List<String>)

    @Query("DELETE FROM album_genres WHERE server_id = :serverId AND owner_id IN (:ownerIds)")
    protected abstract suspend fun deleteAlbumGenresOf(serverId: String, ownerIds: List<String>)

    @Query("DELETE FROM track_artists WHERE server_id = :serverId AND owner_id IN (:ownerIds)")
    protected abstract suspend fun deleteTrackArtistsOf(serverId: String, ownerIds: List<String>)

    @Query("DELETE FROM track_genres WHERE server_id = :serverId AND owner_id IN (:ownerIds)")
    protected abstract suspend fun deleteTrackGenresOf(serverId: String, ownerIds: List<String>)

    @Query(PendingStars.TRACKS)
    protected abstract suspend fun applyPendingTrackStars(serverId: String)

    @Query(PendingStars.ALBUMS)
    protected abstract suspend fun applyPendingAlbumStars(serverId: String)

    @Query(PendingStars.ARTISTS)
    protected abstract suspend fun applyPendingArtistStars(serverId: String)

    private companion object {
        const val CHUNK = 500
    }
}
