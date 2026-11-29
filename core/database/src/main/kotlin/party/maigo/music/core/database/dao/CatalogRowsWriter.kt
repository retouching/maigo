package party.maigo.music.core.database.dao

import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.entity.TrackGenreEntity

/**
 * The catalog row writing shared by the DAOs that store server answers (`DetailDao`, `SearchRowsDao`, `LibraryDao`).
 * Not a DAO itself: Room generates the inherited statements in each DAO that extends it, and the helpers run inside
 * the caller's transaction.
 *
 * - Albums and tracks are upserted, their artist and genre links deleted then inserted again.
 * - Genre rows from links are inserted when missing and never replaced, so the counters `getGenres` filled stay.
 * - A track sent without an album id keeps the one it is stored with.
 * - [applyPendingStars] sets the stars of the rows with a pending `outbox` line back to the wanted state
 *   ([PendingStars]); every write of server stars calls it at the end of its transaction.
 */
@Suppress("TooManyFunctions") // one statement per table and link
abstract class CatalogRowsWriter {
    protected suspend fun writeAlbumRows(serverId: String, albums: List<AlbumWrite>) {
        upsertAlbums(albums.map { it.album })
        insertGenres(albums.flatMap { it.genres }.distinctBy { it.id })
        albums.map { it.album.id }.chunked(CHUNK).forEach { chunk ->
            deleteAlbumArtistsOf(serverId, chunk)
            deleteAlbumGenresOf(serverId, chunk)
        }
        insertAlbumArtists(albums.flatMap { it.artists }.distinct())
        insertAlbumGenres(albums.flatMap { it.albumGenres }.distinct())
    }

    protected suspend fun writeTrackRows(serverId: String, tracks: List<TrackWrite>) {
        val known = tracks.filter { it.track.albumId == null }.map { it.track.id }
            .chunked(CHUNK).flatMap { knownAlbums(serverId, it) }.associate { it.id to it.albumId }
        upsertTracks(tracks.map { write -> write.track.let { it.copy(albumId = it.albumId ?: known[it.id]) } })
        insertGenres(tracks.flatMap { it.genres }.distinctBy { it.id })
        tracks.map { it.track.id }.chunked(CHUNK).forEach { chunk ->
            deleteTrackArtistsOf(serverId, chunk)
            deleteTrackGenresOf(serverId, chunk)
        }
        insertTrackArtists(tracks.flatMap { it.artists }.distinct())
        insertTrackGenres(tracks.flatMap { it.trackGenres }.distinct())
    }

    protected suspend fun applyPendingStars(serverId: String) {
        applyPendingTrackStars(serverId)
        applyPendingAlbumStars(serverId)
        applyPendingArtistStars(serverId)
    }

    @Upsert
    protected abstract suspend fun upsertAlbums(albums: List<AlbumEntity>)

    @Upsert
    protected abstract suspend fun upsertArtists(artists: List<ArtistEntity>)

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

    @Query("SELECT id, album_id FROM tracks WHERE server_id = :serverId AND id IN (:ids) AND album_id IS NOT NULL")
    protected abstract suspend fun knownAlbums(serverId: String, ids: List<String>): List<TrackAlbumRow>

    @Query(PendingStars.TRACKS)
    protected abstract suspend fun applyPendingTrackStars(serverId: String)

    @Query(PendingStars.ALBUMS)
    protected abstract suspend fun applyPendingAlbumStars(serverId: String)

    @Query(PendingStars.ARTISTS)
    protected abstract suspend fun applyPendingArtistStars(serverId: String)
}

/** Ids per `IN (...)` statement, far below SQLite's variable limit. */
internal const val CHUNK = 500
