package party.maigo.music.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery

/**
 * What the database takes on the device, and the clearing of the cache kept in it.
 *
 * [clearCatalog] deletes every per-server catalog and page table (`tracks`, `albums`, `artists`, their links,
 * `genres`, `playlists` and their tracks, `home_lists`, `home_list_entries`, `page_fetches`, `page_entries`) and keeps
 * `servers`, `pins`, `outbox` and `recent_searches`. Add a table here each time a table caches server data (the
 * `StorageDaoTest` fails when one is missing). The external-content FTS5 triggers on `tracks`, `albums` and `artists`
 * follow the deletes, so the search index stays consistent.
 */
@Suppress("TooManyFunctions") // one statement per table
@Dao
abstract class StorageDao {
    @RawQuery
    protected abstract suspend fun pragma(query: SupportSQLiteQuery): Long

    /**
     * The bytes in use: `(page_count - freelist_count) * page_size`. Freed pages are reused by later writes and the
     * file is never vacuumed (see the search index note), so the file size would not drop after a clear.
     */
    open suspend fun usedBytes(): Long {
        val pages = pragma(SimpleSQLiteQuery("PRAGMA page_count"))
        val free = pragma(SimpleSQLiteQuery("PRAGMA freelist_count"))
        val pageSize = pragma(SimpleSQLiteQuery("PRAGMA page_size"))
        return (pages - free).coerceAtLeast(0) * pageSize
    }

    /**
     * Deletes the cached catalog and pages of [serverId], in one transaction: a page fetch stamp never outlives its
     * entries, and a write made by a refresh meanwhile lands whole before or after. The pending favorites (`outbox`)
     * stay and apply again to the rows a later fetch writes.
     */
    @Transaction
    open suspend fun clearCatalog(serverId: String) {
        deletePageEntries(serverId)
        deletePageFetches(serverId)
        deleteHomeListEntries(serverId)
        deleteHomeLists(serverId)
        deletePlaylistTracks(serverId)
        deletePlaylists(serverId)
        deleteTrackArtists(serverId)
        deleteAlbumArtists(serverId)
        deleteTrackGenres(serverId)
        deleteAlbumGenres(serverId)
        deleteGenres(serverId)
        deleteTracks(serverId)
        deleteAlbums(serverId)
        deleteArtists(serverId)
    }

    @Query("DELETE FROM page_entries WHERE server_id = :serverId")
    protected abstract suspend fun deletePageEntries(serverId: String)

    @Query("DELETE FROM page_fetches WHERE server_id = :serverId")
    protected abstract suspend fun deletePageFetches(serverId: String)

    @Query("DELETE FROM home_list_entries WHERE server_id = :serverId")
    protected abstract suspend fun deleteHomeListEntries(serverId: String)

    @Query("DELETE FROM home_lists WHERE server_id = :serverId")
    protected abstract suspend fun deleteHomeLists(serverId: String)

    @Query("DELETE FROM playlist_tracks WHERE server_id = :serverId")
    protected abstract suspend fun deletePlaylistTracks(serverId: String)

    @Query("DELETE FROM playlists WHERE server_id = :serverId")
    protected abstract suspend fun deletePlaylists(serverId: String)

    @Query("DELETE FROM track_artists WHERE server_id = :serverId")
    protected abstract suspend fun deleteTrackArtists(serverId: String)

    @Query("DELETE FROM album_artists WHERE server_id = :serverId")
    protected abstract suspend fun deleteAlbumArtists(serverId: String)

    @Query("DELETE FROM track_genres WHERE server_id = :serverId")
    protected abstract suspend fun deleteTrackGenres(serverId: String)

    @Query("DELETE FROM album_genres WHERE server_id = :serverId")
    protected abstract suspend fun deleteAlbumGenres(serverId: String)

    @Query("DELETE FROM genres WHERE server_id = :serverId")
    protected abstract suspend fun deleteGenres(serverId: String)

    @Query("DELETE FROM tracks WHERE server_id = :serverId")
    protected abstract suspend fun deleteTracks(serverId: String)

    @Query("DELETE FROM albums WHERE server_id = :serverId")
    protected abstract suspend fun deleteAlbums(serverId: String)

    @Query("DELETE FROM artists WHERE server_id = :serverId")
    protected abstract suspend fun deleteArtists(serverId: String)
}
