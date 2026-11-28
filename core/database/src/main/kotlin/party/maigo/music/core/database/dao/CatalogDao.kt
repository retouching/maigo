package party.maigo.music.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.entity.TrackGenreEntity
import party.maigo.music.core.model.library.LibraryCounts

/**
 * Writes and reads of the synced catalog. Every write method runs in a single transaction: the batch
 * `upsert*` methods are one Room `@Upsert` each, [replaceTrackLinks], [replaceAlbumLinks] and [sweep] are
 * `@Transaction` methods. Every row is scoped by its `server_id`.
 *
 * Batch size: one call is one transaction of any size. Keep batches at or below about 500 rows (the sync calls
 * them once per `search3` page); the `IN` lists of the link replacement are chunked at 500.
 *
 * Link targets: links have no foreign key to artists, genres, tracks or albums. The sweep removes the links of
 * swept owners only, so every link target of a current-generation owner must be stamped with the current
 * generation in the same pass, or the sweep leaves dangling links.
 *
 * Genre ids are the raw genre names as the server sends them: `Rock` and `rock` are two genres. The sync mapper
 * decides whether to trim or fold case.
 */
@Suppress("TooManyFunctions") // one Room DAO, with one statement per table, kind of row and sweep step
@Dao
abstract class CatalogDao {
    @Upsert
    abstract suspend fun upsertArtists(artists: List<ArtistEntity>)

    @Upsert
    abstract suspend fun upsertAlbums(albums: List<AlbumEntity>)

    @Upsert
    abstract suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Upsert
    abstract suspend fun upsertGenres(genres: List<GenreEntity>)

    /** Replaces every artist and genre link of the tracks in [ownerIds] with the given rows. */
    @Transaction
    open suspend fun replaceTrackLinks(
        serverId: String,
        ownerIds: List<String>,
        artists: List<TrackArtistEntity>,
        genres: List<TrackGenreEntity>
    ) {
        ownerIds.chunked(CHUNK).forEach { chunk ->
            deleteTrackArtistsOf(serverId, chunk)
            deleteTrackGenresOf(serverId, chunk)
        }
        insertTrackArtists(artists)
        insertTrackGenres(genres)
    }

    /** Replaces every artist and genre link of the albums in [ownerIds] with the given rows. */
    @Transaction
    open suspend fun replaceAlbumLinks(
        serverId: String,
        ownerIds: List<String>,
        artists: List<AlbumArtistEntity>,
        genres: List<AlbumGenreEntity>
    ) {
        ownerIds.chunked(CHUNK).forEach { chunk ->
            deleteAlbumArtistsOf(serverId, chunk)
            deleteAlbumGenresOf(serverId, chunk)
        }
        insertAlbumArtists(artists)
        insertAlbumGenres(genres)
    }

    /**
     * Deletes the rows of [serverId] stamped with a generation older than [generation], and the link rows of
     * the deleted tracks and albums. Other servers and rows of the current generation are left alone.
     *
     * The sweep trusts its caller: a [generation] above the one of the current pass deletes the whole catalog of
     * the server. It must only be called after a complete pass.
     */
    @Transaction
    open suspend fun sweep(serverId: String, generation: Long) {
        deleteStaleTrackArtists(serverId, generation)
        deleteStaleTrackGenres(serverId, generation)
        deleteStaleAlbumArtists(serverId, generation)
        deleteStaleAlbumGenres(serverId, generation)
        deleteStaleTracks(serverId, generation)
        deleteStaleAlbums(serverId, generation)
        deleteStaleArtists(serverId, generation)
        deleteStaleGenres(serverId, generation)
    }

    /** Counts of the catalog of [serverId]. [LibraryCounts.favorites] sums starred tracks, albums and artists. */
    open fun observeCounts(serverId: String): Flow<LibraryCounts> =
        observeCountRows(serverId).map { LibraryCounts(it.artists, it.albums, it.tracks, it.playlists, it.favorites) }
            .distinctUntilChanged()

    @Query(
        """
        SELECT
            (SELECT COUNT(*) FROM artists WHERE server_id = :serverId) AS artists,
            (SELECT COUNT(*) FROM albums WHERE server_id = :serverId) AS albums,
            (SELECT COUNT(*) FROM tracks WHERE server_id = :serverId) AS tracks,
            (SELECT COUNT(*) FROM playlists WHERE server_id = :serverId) AS playlists,
            (SELECT COUNT(*) FROM tracks WHERE server_id = :serverId AND starred_at IS NOT NULL) +
            (SELECT COUNT(*) FROM albums WHERE server_id = :serverId AND starred_at IS NOT NULL) +
            (SELECT COUNT(*) FROM artists WHERE server_id = :serverId AND starred_at IS NOT NULL) AS favorites
        """
    )
    abstract fun observeCountRows(serverId: String): Flow<CatalogCountsRow>

    @Query("SELECT * FROM artists WHERE server_id = :serverId ORDER BY id")
    abstract suspend fun getArtists(serverId: String): List<ArtistEntity>

    @Query("SELECT * FROM albums WHERE server_id = :serverId ORDER BY id")
    abstract suspend fun getAlbums(serverId: String): List<AlbumEntity>

    @Query("SELECT * FROM tracks WHERE server_id = :serverId ORDER BY id")
    abstract suspend fun getTracks(serverId: String): List<TrackEntity>

    @Query("SELECT * FROM genres WHERE server_id = :serverId ORDER BY id")
    abstract suspend fun getGenres(serverId: String): List<GenreEntity>

    @Query("SELECT * FROM track_artists WHERE server_id = :serverId ORDER BY owner_id, role, position")
    abstract suspend fun getTrackArtists(serverId: String): List<TrackArtistEntity>

    @Query("SELECT * FROM album_artists WHERE server_id = :serverId ORDER BY owner_id, role, position")
    abstract suspend fun getAlbumArtists(serverId: String): List<AlbumArtistEntity>

    @Query("SELECT * FROM track_genres WHERE server_id = :serverId ORDER BY owner_id, genre_id")
    abstract suspend fun getTrackGenres(serverId: String): List<TrackGenreEntity>

    @Query("SELECT * FROM album_genres WHERE server_id = :serverId ORDER BY owner_id, genre_id")
    abstract suspend fun getAlbumGenres(serverId: String): List<AlbumGenreEntity>

    @Upsert
    protected abstract suspend fun insertTrackArtists(rows: List<TrackArtistEntity>)

    @Upsert
    protected abstract suspend fun insertAlbumArtists(rows: List<AlbumArtistEntity>)

    @Upsert
    protected abstract suspend fun insertTrackGenres(rows: List<TrackGenreEntity>)

    @Upsert
    protected abstract suspend fun insertAlbumGenres(rows: List<AlbumGenreEntity>)

    @Query("DELETE FROM track_artists WHERE server_id = :serverId AND owner_id IN (:ownerIds)")
    protected abstract suspend fun deleteTrackArtistsOf(serverId: String, ownerIds: List<String>)

    @Query("DELETE FROM track_genres WHERE server_id = :serverId AND owner_id IN (:ownerIds)")
    protected abstract suspend fun deleteTrackGenresOf(serverId: String, ownerIds: List<String>)

    @Query("DELETE FROM album_artists WHERE server_id = :serverId AND owner_id IN (:ownerIds)")
    protected abstract suspend fun deleteAlbumArtistsOf(serverId: String, ownerIds: List<String>)

    @Query("DELETE FROM album_genres WHERE server_id = :serverId AND owner_id IN (:ownerIds)")
    protected abstract suspend fun deleteAlbumGenresOf(serverId: String, ownerIds: List<String>)

    @Query(
        """
        DELETE FROM track_artists WHERE server_id = :serverId AND owner_id IN
            (SELECT id FROM tracks WHERE server_id = :serverId AND sync_generation < :generation)
        """
    )
    protected abstract suspend fun deleteStaleTrackArtists(serverId: String, generation: Long)

    @Query(
        """
        DELETE FROM track_genres WHERE server_id = :serverId AND owner_id IN
            (SELECT id FROM tracks WHERE server_id = :serverId AND sync_generation < :generation)
        """
    )
    protected abstract suspend fun deleteStaleTrackGenres(serverId: String, generation: Long)

    @Query(
        """
        DELETE FROM album_artists WHERE server_id = :serverId AND owner_id IN
            (SELECT id FROM albums WHERE server_id = :serverId AND sync_generation < :generation)
        """
    )
    protected abstract suspend fun deleteStaleAlbumArtists(serverId: String, generation: Long)

    @Query(
        """
        DELETE FROM album_genres WHERE server_id = :serverId AND owner_id IN
            (SELECT id FROM albums WHERE server_id = :serverId AND sync_generation < :generation)
        """
    )
    protected abstract suspend fun deleteStaleAlbumGenres(serverId: String, generation: Long)

    @Query("DELETE FROM tracks WHERE server_id = :serverId AND sync_generation < :generation")
    protected abstract suspend fun deleteStaleTracks(serverId: String, generation: Long)

    @Query("DELETE FROM albums WHERE server_id = :serverId AND sync_generation < :generation")
    protected abstract suspend fun deleteStaleAlbums(serverId: String, generation: Long)

    @Query("DELETE FROM artists WHERE server_id = :serverId AND sync_generation < :generation")
    protected abstract suspend fun deleteStaleArtists(serverId: String, generation: Long)

    @Query("DELETE FROM genres WHERE server_id = :serverId AND sync_generation < :generation")
    protected abstract suspend fun deleteStaleGenres(serverId: String, generation: Long)

    private companion object {
        /** Stays well under SQLite's bound-variable limit. */
        const val CHUNK = 500
    }
}

/** Room projection of the counts query, mapped to `LibraryCounts` by [CatalogDao.observeCounts]. */
data class CatalogCountsRow(val artists: Int, val albums: Int, val tracks: Int, val playlists: Int, val favorites: Int)
