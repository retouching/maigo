package party.maigo.music.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.HomeListEntity
import party.maigo.music.core.database.entity.HomeListEntryEntity
import party.maigo.music.core.database.entity.HomeListType
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.TrackEntity

/**
 * The fresh content of one home list ([list] is a [HomeListType] value): its [albums] (upserted) and their
 * [entries] in order.
 */
class HomeListWrite(val list: String, val albums: List<AlbumEntity>, val entries: List<HomeListEntryEntity>)

/** The favorites of a home refresh: every starred artist, album and track the server returned. */
class HomeStarredWrite(val artists: List<ArtistEntity>, val albums: List<AlbumEntity>, val tracks: List<TrackEntity>)

/** One consistent read of everything the home screen shows, taken in a single transaction. */
class HomeSnapshot(
    val lists: List<HomeListEntity>,
    val recent: List<AlbumEntity>,
    val frequent: List<AlbumEntity>,
    val newest: List<AlbumEntity>,
    val playlists: List<PlaylistEntity>,
    val starredTrackCount: Int
)

/**
 * Reads and writes of the home screen: the album lists ([HomeListType]), the latest playlists and
 * the favorites count. Every write method is one transaction and every row is scoped by its `server_id`.
 */
@Suppress("TooManyFunctions") // one Room DAO, with one statement per table and kind of row
@Dao
abstract class HomeDao {
    /**
     * Emits now, then once per committed write transaction that touched a table the home reads (`home_lists`,
     * `home_list_entries`, `albums`, `playlists`, `tracks`), whatever the server. The value is meaningless: the
     * collector reads what it needs, the home with one [snapshot] per emission, so a refresh costs one read.
     */
    open fun observeHomeInvalidation(serverId: String): Flow<Unit> =
        observeHomeTables(SimpleSQLiteQuery("SELECT 1")).map { }

    @RawQuery(
        observedEntities = [
            HomeListEntity::class,
            HomeListEntryEntity::class,
            AlbumEntity::class,
            PlaylistEntity::class,
            TrackEntity::class
        ]
    )
    protected abstract fun observeHomeTables(query: SupportSQLiteQuery): Flow<Int>

    /**
     * Replaces the entries of [list] with [entries] and upserts [albums] and the list header stamped [fetchedAt],
     * in one transaction.
     *
     * It rewrites whole album rows, `starred_at` included: an album already starred is overwritten with the star
     * of the list row. A refresh must therefore go through [writeHome], never through [replaceList] alone. Pending
     * favorites are applied again at the end ([applyPendingStars]).
     */
    @Transaction
    open suspend fun replaceList(
        serverId: String,
        list: String,
        fetchedAt: Long,
        albums: List<AlbumEntity>,
        entries: List<HomeListEntryEntity>
    ) {
        writeList(serverId, list, fetchedAt, albums, entries)
        applyPendingStars(serverId)
    }

    private suspend fun writeList(
        serverId: String,
        list: String,
        fetchedAt: Long,
        albums: List<AlbumEntity>,
        entries: List<HomeListEntryEntity>
    ) {
        upsertAlbums(albums)
        deleteEntriesOf(serverId, list)
        insertEntries(entries)
        upsertList(HomeListEntity(serverId, list, fetchedAt))
    }

    /**
     * Writes a whole home refresh at once. Favorites are reset first, then the lists, the playlists (the ones
     * missing from [playlists] are deleted) and the [starred] rows are written, so a favorite removed on the server
     * ends up with no star. Starred rows come last: they carry the star the lists' rows may lack. The pending
     * favorites of the `outbox` are applied last ([applyPendingStars]), so a refresh never undoes them.
     */
    @Transaction
    open suspend fun writeHome(
        serverId: String,
        fetchedAt: Long,
        lists: List<HomeListWrite>,
        playlists: List<PlaylistEntity>,
        starred: HomeStarredWrite
    ) {
        clearStarred(serverId)
        lists.forEach { writeList(serverId, it.list, fetchedAt, it.albums, it.entries) }
        upsertPlaylists(playlists)
        deleteMissingPlaylists(serverId, playlists.map { it.id })
        upsertArtists(starred.artists)
        upsertAlbums(starred.albums)
        upsertTracks(starred.tracks)
        applyPendingStars(serverId)
    }

    /** Sets `starred_at` of every row of [serverId] with a pending `outbox` line to the wanted state. */
    protected open suspend fun applyPendingStars(serverId: String) {
        applyPendingTrackStars(serverId)
        applyPendingAlbumStars(serverId)
        applyPendingArtistStars(serverId)
    }

    /** Sets `starred_at` to null on every track, album and artist of [serverId]. */
    @Transaction
    open suspend fun clearStarred(serverId: String) {
        clearStarredTracks(serverId)
        clearStarredAlbums(serverId)
        clearStarredArtists(serverId)
    }

    /**
     * Reads the list headers, the three rows (at most [rowSize] albums each), the [playlistLimit] latest playlists
     * and the starred track count in one transaction, so a concurrent [writeHome] is seen whole or not at all.
     */
    @Transaction
    open suspend fun snapshot(serverId: String, rowSize: Int, playlistLimit: Int): HomeSnapshot = HomeSnapshot(
        lists = listHeaders(serverId),
        recent = listAlbums(serverId, HomeListType.RECENT, rowSize),
        frequent = listAlbums(serverId, HomeListType.FREQUENT, rowSize),
        newest = listAlbums(serverId, HomeListType.NEWEST, rowSize),
        playlists = recentPlaylists(serverId, playlistLimit),
        starredTrackCount = starredTrackCount(serverId)
    )

    @Query(
        """
        SELECT albums.* FROM home_list_entries
        JOIN albums ON albums.server_id = home_list_entries.server_id AND albums.id = home_list_entries.album_id
        WHERE home_list_entries.server_id = :serverId AND home_list_entries.list = :list
        ORDER BY home_list_entries.position
        LIMIT :limit
        """
    )
    protected abstract suspend fun listAlbums(serverId: String, list: String, limit: Int): List<AlbumEntity>

    @Query("SELECT * FROM home_lists WHERE server_id = :serverId")
    protected abstract suspend fun listHeaders(serverId: String): List<HomeListEntity>

    @Query("SELECT * FROM playlists WHERE server_id = :serverId ORDER BY changed_at DESC, id LIMIT :limit")
    protected abstract suspend fun recentPlaylists(serverId: String, limit: Int): List<PlaylistEntity>

    @Query("SELECT COUNT(*) FROM tracks WHERE server_id = :serverId AND starred_at IS NOT NULL")
    protected abstract suspend fun starredTrackCount(serverId: String): Int

    @Query("SELECT * FROM home_lists WHERE server_id = :serverId")
    abstract fun observeLists(serverId: String): Flow<List<HomeListEntity>>

    @Upsert
    protected abstract suspend fun upsertAlbums(albums: List<AlbumEntity>)

    @Upsert
    protected abstract suspend fun upsertArtists(artists: List<ArtistEntity>)

    @Upsert
    protected abstract suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Upsert
    protected abstract suspend fun upsertPlaylists(playlists: List<PlaylistEntity>)

    @Upsert
    protected abstract suspend fun upsertList(list: HomeListEntity)

    @Upsert
    protected abstract suspend fun insertEntries(entries: List<HomeListEntryEntity>)

    @Query("DELETE FROM home_list_entries WHERE server_id = :serverId AND list = :list")
    protected abstract suspend fun deleteEntriesOf(serverId: String, list: String)

    @Query("DELETE FROM playlists WHERE server_id = :serverId AND id NOT IN (:keepIds)")
    protected abstract suspend fun deleteMissingPlaylists(serverId: String, keepIds: List<String>)

    @Query(PendingStars.TRACKS)
    protected abstract suspend fun applyPendingTrackStars(serverId: String)

    @Query(PendingStars.ALBUMS)
    protected abstract suspend fun applyPendingAlbumStars(serverId: String)

    @Query(PendingStars.ARTISTS)
    protected abstract suspend fun applyPendingArtistStars(serverId: String)

    @Query("UPDATE tracks SET starred_at = NULL WHERE server_id = :serverId AND starred_at IS NOT NULL")
    protected abstract suspend fun clearStarredTracks(serverId: String)

    @Query("UPDATE albums SET starred_at = NULL WHERE server_id = :serverId AND starred_at IS NOT NULL")
    protected abstract suspend fun clearStarredAlbums(serverId: String)

    @Query("UPDATE artists SET starred_at = NULL WHERE server_id = :serverId AND starred_at IS NOT NULL")
    protected abstract suspend fun clearStarredArtists(serverId: String)
}
