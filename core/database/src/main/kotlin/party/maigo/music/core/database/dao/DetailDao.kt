package party.maigo.music.core.database.dao

import androidx.room.ColumnInfo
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
import party.maigo.music.core.database.entity.PageEntryEntity
import party.maigo.music.core.database.entity.PageFetchEntity
import party.maigo.music.core.database.entity.PageKey
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.PlaylistTrackEntity
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.entity.TrackGenreEntity

/** An album row to write with its artist and genre links ([genres] are the genre rows the links point to). */
class AlbumWrite(
    val album: AlbumEntity,
    val artists: List<AlbumArtistEntity>,
    val genres: List<GenreEntity>,
    val albumGenres: List<AlbumGenreEntity>
)

/** A track row to write with its artist and genre links ([genres] are the genre rows the links point to). */
class TrackWrite(
    val track: TrackEntity,
    val artists: List<TrackArtistEntity>,
    val genres: List<GenreEntity>,
    val trackGenres: List<TrackGenreEntity>
)

/** What the album page reads: the album, its tracks by disc, number then id, and their artist links (role `ARTIST`). */
class AlbumSnapshot(
    val album: AlbumEntity,
    val albumArtists: List<AlbumArtistEntity>,
    val tracks: List<TrackEntity>,
    val trackArtists: List<TrackArtistEntity>
)

/** What the artist page reads: the artist and its albums, newest year first. */
class ArtistSnapshot(val artist: ArtistEntity, val albums: List<AlbumEntity>)

/** What the playlist page reads: the playlist, its tracks by position (a track twice shows twice), artist links. */
class PlaylistSnapshot(
    val playlist: PlaylistEntity,
    val tracks: List<TrackEntity>,
    val trackArtists: List<TrackArtistEntity>
)

/** The album a stored track belongs to. */
class TrackAlbumRow(val id: String, @ColumnInfo(name = "album_id") val albumId: String)

/**
 * The album, artist and playlist pages: one transaction per page write and one transaction per page read.
 *
 * A page reads as null until its `page_fetches` stamp exists, so rows other pages cached (an album from the home, a
 * starred track) never show as a half-filled page. Every write stamps the page; a write that is not `fresh` (the
 * answer may predate a change the server took meanwhile) stamps it at 0, so the rows read but the next open fetches
 * again. Every write ends with the pending favorites of the `outbox` applied again ([PendingStars]).
 *
 * Genre rows from links are inserted when missing and never replaced, so the counters `getGenres` filled stay.
 */
@Suppress("TooManyFunctions") // one Room DAO, with one statement per table and kind of page
@Dao
abstract class DetailDao {
    /**
     * Emits now, then once per committed write that touched a table a page reads, whatever the server. The value is
     * meaningless: the collector reads a snapshot per emission, so a page never mixes two states.
     */
    open fun observeInvalidation(): Flow<Unit> = observeTables(SimpleSQLiteQuery("SELECT 1")).map { }

    @RawQuery(
        observedEntities = [
            AlbumEntity::class,
            ArtistEntity::class,
            TrackEntity::class,
            AlbumArtistEntity::class,
            TrackArtistEntity::class,
            PlaylistEntity::class,
            PlaylistTrackEntity::class,
            PageFetchEntity::class,
            PageEntryEntity::class
        ]
    )
    protected abstract fun observeTables(query: SupportSQLiteQuery): Flow<Int>

    /** The album [id] with its tracks, or null until its page was fetched. */
    @Transaction
    open suspend fun albumSnapshot(serverId: String, id: String): AlbumSnapshot? =
        album(serverId, id)?.takeIf { isFetched(serverId, PageKey.album(id)) }?.let { album ->
            AlbumSnapshot(
                album = album,
                albumArtists = albumArtistsOf(serverId, id),
                tracks = tracksOfAlbum(serverId, id),
                trackArtists = trackArtistsOfAlbum(serverId, id)
            )
        }

    /** The artist [id] with its albums, or null until its page was fetched. */
    @Transaction
    open suspend fun artistSnapshot(serverId: String, id: String): ArtistSnapshot? =
        artist(serverId, id)?.takeIf { isFetched(serverId, PageKey.artist(id)) }?.let { artist ->
            ArtistSnapshot(artist, albumsOfArtist(serverId, PageKey.artist(id)))
        }

    /** The playlist [id] with its tracks, or null until its page was fetched. */
    @Transaction
    open suspend fun playlistSnapshot(serverId: String, id: String): PlaylistSnapshot? =
        playlist(serverId, id)?.takeIf { isFetched(serverId, PageKey.playlist(id)) }?.let { playlist ->
            PlaylistSnapshot(playlist, tracksOfPlaylist(serverId, id), trackArtistsOfPlaylist(serverId, id))
        }

    /**
     * Writes the album page in one transaction: the album, its tracks (the ones it no longer has are deleted with
     * their links, or detached when still needed; none when the answer has no track for an album that has songs),
     * the links, then the pending stars, and the stamp [PageKey.album] ([fetchedAt], or 0 when not [fresh]).
     */
    @Suppress("LongParameterList") // the server, the page rows and the stamp
    @Transaction
    open suspend fun writeAlbum(
        serverId: String,
        album: AlbumWrite,
        tracks: List<TrackWrite>,
        fetchedAt: Long,
        fresh: Boolean = true
    ) {
        val unique = tracks.distinctBy { it.track.id }
        writeAlbums(serverId, listOf(album))
        // An empty answer for an album that has songs is a transient server state: keep what is cached.
        if (unique.isNotEmpty() || album.album.songCount == 0) {
            removeDroppedTracks(serverId, album.album.id, unique.map { it.track.id }.toSet())
        }
        writeTracks(serverId, unique)
        applyPendingStars(serverId)
        upsertFetch(stamp(serverId, PageKey.album(album.album.id), fetchedAt, fresh))
    }

    /**
     * Writes the artist page in one transaction: the artist, its [albums] (rows and links) as the page entries in
     * the server's order, then the pending stars and the stamp [PageKey.artist].
     */
    @Suppress("LongParameterList") // the server, the page rows and the stamp
    @Transaction
    open suspend fun writeArtist(
        serverId: String,
        artist: ArtistEntity,
        albums: List<AlbumWrite>,
        fetchedAt: Long,
        fresh: Boolean = true
    ) {
        val unique = albums.distinctBy { it.album.id }
        val key = PageKey.artist(artist.id)
        upsertArtist(artist)
        writeAlbums(serverId, unique)
        deleteEntriesOf(serverId, key)
        upsertEntries(unique.mapIndexed { index, write -> PageEntryEntity(serverId, key, index, write.album.id) })
        applyPendingStars(serverId)
        upsertFetch(stamp(serverId, key, fetchedAt, fresh))
    }

    /**
     * Writes the playlist page in one transaction: the playlist, its entries replaced by [tracks] (positions from 0,
     * a track twice kept twice), the track rows and links, then the pending stars and the stamp [PageKey.playlist].
     */
    @Suppress("LongParameterList") // the server, the page rows and the stamp
    @Transaction
    open suspend fun writePlaylist(
        serverId: String,
        playlist: PlaylistEntity,
        tracks: List<TrackWrite>,
        fetchedAt: Long,
        fresh: Boolean = true
    ) {
        upsertPlaylist(playlist)
        deletePlaylistEntries(serverId, playlist.id)
        writeTracks(serverId, tracks.distinctBy { it.track.id })
        upsertPlaylistEntries(
            tracks.mapIndexed { index, write -> PlaylistTrackEntity(serverId, playlist.id, index, write.track.id) }
        )
        applyPendingStars(serverId)
        upsertFetch(stamp(serverId, PageKey.playlist(playlist.id), fetchedAt, fresh))
    }

    private fun stamp(serverId: String, key: String, fetchedAt: Long, fresh: Boolean) =
        PageFetchEntity(serverId, key, if (fresh) fetchedAt else 0L, nextOffset = 0, endReached = true)

    private suspend fun writeAlbums(serverId: String, albums: List<AlbumWrite>) {
        upsertAlbums(albums.map { it.album })
        insertGenres(albums.flatMap { it.genres }.distinctBy { it.id })
        albums.map { it.album.id }.chunked(CHUNK).forEach { chunk ->
            deleteAlbumArtistsOf(serverId, chunk)
            deleteAlbumGenresOf(serverId, chunk)
        }
        insertAlbumArtists(albums.flatMap { it.artists }.distinct())
        insertAlbumGenres(albums.flatMap { it.albumGenres }.distinct())
    }

    /**
     * Drops the tracks of [albumId] that the server no longer lists. A track a star or a cached playlist still needs
     * keeps its row, detached from the album (`album_id` null); the others are deleted with their links.
     */
    private suspend fun removeDroppedTracks(serverId: String, albumId: String, keep: Set<String>) {
        val dropped = storedTrackIds(serverId, albumId).filterNot { it in keep }
        val needed = dropped.chunked(CHUNK).flatMap { neededTrackIds(serverId, it) }.toSet()
        needed.chunked(CHUNK).forEach { detachTracks(serverId, it) }
        dropped.filterNot { it in needed }.chunked(CHUNK).forEach { chunk ->
            deleteTrackArtistsOf(serverId, chunk)
            deleteTrackGenresOf(serverId, chunk)
            deleteTracks(serverId, chunk)
        }
    }

    private suspend fun writeTracks(serverId: String, tracks: List<TrackWrite>) {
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

    private suspend fun applyPendingStars(serverId: String) {
        applyPendingTrackStars(serverId)
        applyPendingAlbumStars(serverId)
        applyPendingArtistStars(serverId)
    }

    @Query("SELECT EXISTS(SELECT 1 FROM page_fetches WHERE server_id = :serverId AND page_key = :key)")
    protected abstract suspend fun isFetched(serverId: String, key: String): Boolean

    @Query("SELECT * FROM albums WHERE server_id = :serverId AND id = :id")
    protected abstract suspend fun album(serverId: String, id: String): AlbumEntity?

    @Query("SELECT * FROM artists WHERE server_id = :serverId AND id = :id")
    protected abstract suspend fun artist(serverId: String, id: String): ArtistEntity?

    @Query("SELECT * FROM playlists WHERE server_id = :serverId AND id = :id")
    protected abstract suspend fun playlist(serverId: String, id: String): PlaylistEntity?

    @Query(
        "SELECT * FROM album_artists WHERE server_id = :serverId AND owner_id = :albumId AND role = 'ALBUM_ARTIST' " +
            "ORDER BY position"
    )
    protected abstract suspend fun albumArtistsOf(serverId: String, albumId: String): List<AlbumArtistEntity>

    @Query(
        "SELECT * FROM tracks WHERE server_id = :serverId AND album_id = :albumId " +
            "ORDER BY COALESCE(disc_number, 1), track_number, id"
    )
    protected abstract suspend fun tracksOfAlbum(serverId: String, albumId: String): List<TrackEntity>

    @Query(
        "SELECT * FROM track_artists WHERE server_id = :serverId AND role = 'ARTIST' AND owner_id IN (" +
            "SELECT id FROM tracks WHERE server_id = :serverId AND album_id = :albumId) ORDER BY owner_id, position"
    )
    protected abstract suspend fun trackArtistsOfAlbum(serverId: String, albumId: String): List<TrackArtistEntity>

    @Query(
        "SELECT albums.* FROM page_entries " +
            "JOIN albums ON albums.server_id = page_entries.server_id AND albums.id = page_entries.item_id " +
            "WHERE page_entries.server_id = :serverId AND page_entries.page_key = :key " +
            "ORDER BY albums.year DESC, albums.name_norm, albums.id"
    )
    protected abstract suspend fun albumsOfArtist(serverId: String, key: String): List<AlbumEntity>

    @Query(
        "SELECT tracks.* FROM playlist_tracks " +
            "JOIN tracks ON tracks.server_id = playlist_tracks.server_id AND tracks.id = playlist_tracks.track_id " +
            "WHERE playlist_tracks.server_id = :serverId AND playlist_tracks.playlist_id = :playlistId " +
            "ORDER BY playlist_tracks.position"
    )
    protected abstract suspend fun tracksOfPlaylist(serverId: String, playlistId: String): List<TrackEntity>

    @Query(
        "SELECT * FROM track_artists WHERE server_id = :serverId AND role = 'ARTIST' AND owner_id IN (" +
            "SELECT track_id FROM playlist_tracks WHERE server_id = :serverId AND playlist_id = :playlistId) " +
            "ORDER BY owner_id, position"
    )
    protected abstract suspend fun trackArtistsOfPlaylist(serverId: String, playlistId: String): List<TrackArtistEntity>

    @Upsert
    protected abstract suspend fun upsertAlbums(albums: List<AlbumEntity>)

    @Upsert
    protected abstract suspend fun upsertArtist(artist: ArtistEntity)

    @Upsert
    protected abstract suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Upsert
    protected abstract suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Upsert
    protected abstract suspend fun upsertPlaylistEntries(entries: List<PlaylistTrackEntity>)

    @Upsert
    protected abstract suspend fun upsertEntries(entries: List<PageEntryEntity>)

    @Upsert
    protected abstract suspend fun upsertFetch(fetch: PageFetchEntity)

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

    @Query("SELECT id FROM tracks WHERE server_id = :serverId AND album_id = :albumId")
    protected abstract suspend fun storedTrackIds(serverId: String, albumId: String): List<String>

    /** The tracks of [ids] a star or a cached playlist still needs. */
    @Query(
        "SELECT id FROM tracks WHERE server_id = :serverId AND id IN (:ids) AND (starred_at IS NOT NULL OR id IN (" +
            "SELECT track_id FROM playlist_tracks WHERE server_id = :serverId))"
    )
    protected abstract suspend fun neededTrackIds(serverId: String, ids: List<String>): List<String>

    @Query("SELECT id, album_id FROM tracks WHERE server_id = :serverId AND id IN (:ids) AND album_id IS NOT NULL")
    protected abstract suspend fun knownAlbums(serverId: String, ids: List<String>): List<TrackAlbumRow>

    @Query("UPDATE tracks SET album_id = NULL WHERE server_id = :serverId AND id IN (:ids)")
    protected abstract suspend fun detachTracks(serverId: String, ids: List<String>)

    @Query("DELETE FROM tracks WHERE server_id = :serverId AND id IN (:ids)")
    protected abstract suspend fun deleteTracks(serverId: String, ids: List<String>)

    @Query("DELETE FROM page_entries WHERE server_id = :serverId AND page_key = :key")
    protected abstract suspend fun deleteEntriesOf(serverId: String, key: String)

    @Query("DELETE FROM playlist_tracks WHERE server_id = :serverId AND playlist_id = :playlistId")
    protected abstract suspend fun deletePlaylistEntries(serverId: String, playlistId: String)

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
