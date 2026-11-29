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
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.HomeListEntity
import party.maigo.music.core.database.entity.HomeListEntryEntity
import party.maigo.music.core.database.entity.HomeListType
import party.maigo.music.core.database.entity.PageEntryEntity
import party.maigo.music.core.database.entity.PageKey
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.TrackEntity

/**
 * The fresh content of one home list ([list] is a [HomeListType] value): its [albums] (rows and links, written
 * through [CatalogRowsWriter]) and their [entries] in order.
 */
class HomeListWrite(val list: String, val albums: List<AlbumWrite>, val entries: List<HomeListEntryEntity>)

/**
 * The quick picks of a home refresh: the [tracks] in order (rows and links, written through [CatalogRowsWriter]),
 * listed under [PageKey.HOME_PICKS] and stamped under [HomeListType.PICKS].
 */
class HomePicksWrite(val tracks: List<TrackWrite>)

/** The favorites of a home refresh: every starred artist, album and track the server returned. */
class HomeStarredWrite(val artists: List<ArtistEntity>, val albums: List<AlbumWrite>, val tracks: List<TrackWrite>)

/**
 * What a home refresh adds to the lists: the [artists] of the artists row (written as `page_entries` under
 * [PageKey.HOME_ARTISTS], in order) and the genre rows with the counters `getGenres` answered ([genres]).
 */
class HomeBrowseWrite(val artists: List<ArtistEntity> = emptyList(), val genres: List<GenreEntity> = emptyList())

/** One genre carousel read back: the genre [name] and its [albums] in order. */
class HomeGenreAlbums(val name: String, val albums: List<AlbumEntity>)

/** One consistent read of everything the home screen shows, taken in a single transaction. */
@Suppress("LongParameterList") // one field per list the home reads
class HomeSnapshot(
    val lists: List<HomeListEntity>,
    val recent: List<AlbumEntity>,
    val latest: List<AlbumEntity>,
    val newest: List<AlbumEntity>,
    val random: List<AlbumEntity>,
    /** The quick picks in order, at most [HomeDao.PICK_LIMIT]. */
    val picks: List<TrackEntity>,
    val artists: List<ArtistEntity>,
    val genres: List<GenreEntity>,
    val genreAlbums: List<HomeGenreAlbums>,
    val playlists: List<PlaylistEntity>,
    val starredTrackCount: Int,
    /** Album id to the id of its first album artist (lowest position), for the albums of every list above. */
    val albumArtistIds: Map<String, String> = emptyMap()
)

/**
 * Reads and writes of the home screen: the album lists ([HomeListType]), the artists row, the main genres, the
 * latest playlists and the favorites count. Every write method is one transaction and every row is scoped by its
 * `server_id`. Rows and links go through [CatalogRowsWriter] like the other DAOs that store server answers: genre
 * rows from links are inserted when missing and never replaced, so the counters of `getGenres` stay.
 */
@Suppress("TooManyFunctions") // one Room DAO, with one statement per table and kind of row
@Dao
abstract class HomeDao : CatalogRowsWriter() {
    /**
     * Emits now, then once per committed write transaction that touched a table the home reads (`home_lists`,
     * `home_list_entries`, `albums`, `artists`, `genres`, `page_entries`, `playlists`, `tracks`), whatever the
     * server. The value is meaningless: the collector reads what it needs, the home with one [snapshot] per
     * emission, so a refresh costs one read.
     */
    open fun observeHomeInvalidation(serverId: String): Flow<Unit> =
        observeHomeTables(SimpleSQLiteQuery("SELECT 1")).map { }

    @RawQuery(
        observedEntities = [
            HomeListEntity::class,
            HomeListEntryEntity::class,
            AlbumEntity::class,
            ArtistEntity::class,
            GenreEntity::class,
            PageEntryEntity::class,
            PlaylistEntity::class,
            TrackEntity::class
        ]
    )
    protected abstract fun observeHomeTables(query: SupportSQLiteQuery): Flow<Int>

    /**
     * Replaces the entries of [list] with [entries] and writes [albums] and the list header stamped [fetchedAt],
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
        albums: List<AlbumWrite>,
        entries: List<HomeListEntryEntity>
    ) {
        writeList(serverId, list, fetchedAt, albums, entries)
        applyPendingStars(serverId)
    }

    private suspend fun writeList(
        serverId: String,
        list: String,
        fetchedAt: Long,
        albums: List<AlbumWrite>,
        entries: List<HomeListEntryEntity>
    ) {
        writeAlbumRows(serverId, albums.distinctBy { it.album.id })
        deleteEntriesOf(serverId, list)
        insertEntries(entries)
        upsertList(HomeListEntity(serverId, list, fetchedAt))
    }

    /**
     * Writes a whole home refresh at once. Favorites are reset first, then the lists (the genre lists of an earlier
     * refresh are dropped first), the playlists (the ones missing from [playlists] are deleted), the artists row and
     * the genre counters of [browse], and the [starred] rows are written, so a favorite removed on the server ends
     * up with no star. Starred rows come last: they carry the star the lists' rows may lack. The pending favorites of
     * the `outbox` are applied last ([applyPendingStars]), so a refresh never undoes them.
     *
     * When not [fresh] (the answers may predate a favorite the server took, see `OutboxFlusher.settled`), the list
     * headers are stamped 0 instead of [fetchedAt]: the rows read, the next open fetches again.
     */
    @Suppress("LongParameterList") // the refresh's four parts, then its freshness
    @Transaction
    open suspend fun writeHome(
        serverId: String,
        fetchedAt: Long,
        lists: List<HomeListWrite>,
        playlists: List<PlaylistEntity>,
        starred: HomeStarredWrite,
        browse: HomeBrowseWrite = HomeBrowseWrite(),
        fresh: Boolean = true,
        picks: HomePicksWrite? = null
    ) {
        clearStarred(serverId)
        deleteGenreEntries(serverId)
        deleteGenreHeaders(serverId)
        val stamp = if (fresh) fetchedAt else 0L
        lists.forEach { writeList(serverId, it.list, stamp, it.albums, it.entries) }
        picks?.let { writePicks(serverId, it, stamp) }
        upsertPlaylists(playlists)
        deleteMissingPlaylists(serverId, playlists.map { it.id })
        writeBrowse(serverId, browse)
        upsertArtists(starred.artists)
        writeAlbumRows(serverId, starred.albums.distinctBy { it.album.id })
        writeTrackRows(serverId, starred.tracks.distinctBy { it.track.id })
        applyPendingStars(serverId)
    }

    private suspend fun writePicks(serverId: String, picks: HomePicksWrite, stamp: Long) {
        val tracks = picks.tracks.distinctBy { it.track.id }
        writeTrackRows(serverId, tracks)
        deletePageEntriesOf(serverId, PageKey.HOME_PICKS)
        upsertPageEntries(tracks.mapIndexed { i, t -> PageEntryEntity(serverId, PageKey.HOME_PICKS, i, t.track.id) })
        upsertList(HomeListEntity(serverId, HomeListType.PICKS, stamp))
    }

    private suspend fun writeBrowse(serverId: String, browse: HomeBrowseWrite) {
        upsertArtists(browse.artists.distinctBy { it.id })
        deletePageEntriesOf(serverId, PageKey.HOME_ARTISTS)
        upsertPageEntries(
            browse.artists.distinctBy { it.id }
                .mapIndexed { i, artist -> PageEntryEntity(serverId, PageKey.HOME_ARTISTS, i, artist.id) }
        )
        upsertGenres(browse.genres)
    }

    /** Sets `starred_at` to null on every track, album and artist of [serverId]. */
    @Transaction
    open suspend fun clearStarred(serverId: String) {
        clearStarredTracks(serverId)
        clearStarredAlbums(serverId)
        clearStarredArtists(serverId)
    }

    /**
     * Reads the list headers, the album rows (at most [listLimit] albums each), the artists row (at most
     * [rowSize]), the [genreLimit] main genres (most albums first), the albums of the genre lists the last refresh
     * wrote, the [playlistLimit] latest playlists and the starred track count in one transaction, so a concurrent
     * [writeHome] is seen whole or not at all. The quick picks are cut at [PICK_LIMIT].
     */
    @Transaction
    open suspend fun snapshot(
        serverId: String,
        rowSize: Int,
        playlistLimit: Int,
        genreLimit: Int = GENRE_LIMIT,
        listLimit: Int = rowSize
    ): HomeSnapshot {
        val genres = mainGenres(serverId, genreLimit)
        val recent = listAlbums(serverId, HomeListType.RECENT, listLimit)
        val latest = listAlbums(serverId, HomeListType.LATEST, listLimit)
        val newest = listAlbums(serverId, HomeListType.NEWEST, listLimit)
        val random = listAlbums(serverId, HomeListType.RANDOM, listLimit)
        val genreAlbums = writtenGenreNames(serverId).map {
            HomeGenreAlbums(it, listAlbums(serverId, HomeListType.genre(it), listLimit))
        }
        val albumIds = (
            recent + latest + newest + random + genreAlbums.flatMap {
                it.albums
            }
            ).map { it.id }.distinct()
        return HomeSnapshot(
            lists = listHeaders(serverId),
            recent = recent,
            latest = latest,
            newest = newest,
            random = random,
            picks = listPicks(serverId, PageKey.HOME_PICKS, PICK_LIMIT),
            artists = homeArtists(serverId, PageKey.HOME_ARTISTS, rowSize),
            genres = genres,
            genreAlbums = genreAlbums,
            playlists = recentPlaylists(serverId, playlistLimit),
            starredTrackCount = starredTrackCount(serverId),
            albumArtistIds = albumIds.chunked(ARTIST_QUERY_CHUNK).flatMap { firstAlbumArtists(serverId, it) }
                .groupBy { it.ownerId }
                .mapValues { (_, rows) -> rows.first().artistId }
        )
    }

    /** The album artists of [albumIds] in one query, ordered so the first row of an album is its lowest position. */
    @Query(
        "SELECT * FROM album_artists WHERE server_id = :serverId AND owner_id IN (:albumIds) " +
            "AND role = 'ALBUM_ARTIST' ORDER BY owner_id, position"
    )
    protected abstract suspend fun firstAlbumArtists(serverId: String, albumIds: List<String>): List<AlbumArtistEntity>

    /** The genres whose list the last refresh wrote, most albums first then by name. */
    @Query(
        "SELECT substr(home_lists.list, length('" + HomeListType.GENRE + "') + 1) AS name FROM home_lists " +
            "LEFT JOIN genres ON genres.server_id = home_lists.server_id AND " +
            "genres.id = substr(home_lists.list, length('" + HomeListType.GENRE + "') + 1) " +
            "WHERE home_lists.server_id = :serverId AND " +
            "substr(home_lists.list, 1, length('" + HomeListType.GENRE + "')) = '" + HomeListType.GENRE + "' " +
            "ORDER BY COALESCE(genres.album_count, 0) DESC, name"
    )
    protected abstract suspend fun writtenGenreNames(serverId: String): List<String>

    @Query(
        "SELECT * FROM genres WHERE server_id = :serverId AND album_count > 0 " +
            "ORDER BY album_count DESC, id LIMIT :limit"
    )
    protected abstract suspend fun mainGenres(serverId: String, limit: Int): List<GenreEntity>

    @Query(
        "SELECT artists.* FROM page_entries " +
            "JOIN artists ON artists.server_id = page_entries.server_id AND artists.id = page_entries.item_id " +
            "WHERE page_entries.server_id = :serverId AND page_entries.page_key = :key " +
            "ORDER BY page_entries.position LIMIT :limit"
    )
    protected abstract suspend fun homeArtists(serverId: String, key: String, limit: Int): List<ArtistEntity>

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

    @Query(
        "SELECT tracks.* FROM page_entries " +
            "JOIN tracks ON tracks.server_id = page_entries.server_id AND tracks.id = page_entries.item_id " +
            "WHERE page_entries.server_id = :serverId AND page_entries.page_key = :key " +
            "ORDER BY page_entries.position LIMIT :limit"
    )
    protected abstract suspend fun listPicks(serverId: String, key: String, limit: Int): List<TrackEntity>

    @Query("SELECT * FROM home_lists WHERE server_id = :serverId")
    protected abstract suspend fun listHeaders(serverId: String): List<HomeListEntity>

    @Query("SELECT * FROM playlists WHERE server_id = :serverId ORDER BY changed_at DESC, id LIMIT :limit")
    protected abstract suspend fun recentPlaylists(serverId: String, limit: Int): List<PlaylistEntity>

    @Query("SELECT COUNT(*) FROM tracks WHERE server_id = :serverId AND starred_at IS NOT NULL")
    protected abstract suspend fun starredTrackCount(serverId: String): Int

    @Query("SELECT * FROM home_lists WHERE server_id = :serverId")
    abstract fun observeLists(serverId: String): Flow<List<HomeListEntity>>

    @Upsert
    protected abstract suspend fun upsertPlaylists(playlists: List<PlaylistEntity>)

    @Upsert
    protected abstract suspend fun upsertGenres(genres: List<GenreEntity>)

    @Upsert
    protected abstract suspend fun upsertPageEntries(entries: List<PageEntryEntity>)

    @Query("DELETE FROM page_entries WHERE server_id = :serverId AND page_key = :key")
    protected abstract suspend fun deletePageEntriesOf(serverId: String, key: String)

    @Query(
        "DELETE FROM home_list_entries WHERE server_id = :serverId AND " +
            "substr(list, 1, length('" + HomeListType.GENRE + "')) = '" + HomeListType.GENRE + "'"
    )
    protected abstract suspend fun deleteGenreEntries(serverId: String)

    @Query(
        "DELETE FROM home_lists WHERE server_id = :serverId AND " +
            "substr(list, 1, length('" + HomeListType.GENRE + "')) = '" + HomeListType.GENRE + "'"
    )
    protected abstract suspend fun deleteGenreHeaders(serverId: String)

    @Upsert
    protected abstract suspend fun upsertList(list: HomeListEntity)

    @Upsert
    protected abstract suspend fun insertEntries(entries: List<HomeListEntryEntity>)

    @Query("DELETE FROM home_list_entries WHERE server_id = :serverId AND list = :list")
    protected abstract suspend fun deleteEntriesOf(serverId: String, list: String)

    @Query("DELETE FROM playlists WHERE server_id = :serverId AND id NOT IN (:keepIds)")
    protected abstract suspend fun deleteMissingPlaylists(serverId: String, keepIds: List<String>)

    @Query("UPDATE tracks SET starred_at = NULL WHERE server_id = :serverId AND starred_at IS NOT NULL")
    protected abstract suspend fun clearStarredTracks(serverId: String)

    @Query("UPDATE albums SET starred_at = NULL WHERE server_id = :serverId AND starred_at IS NOT NULL")
    protected abstract suspend fun clearStarredAlbums(serverId: String)

    @Query("UPDATE artists SET starred_at = NULL WHERE server_id = :serverId AND starred_at IS NOT NULL")
    protected abstract suspend fun clearStarredArtists(serverId: String)

    companion object {
        /** The genres the category tiles show. */
        const val GENRE_LIMIT = 7

        /** Album ids per artist query, well under SQLite's variable limit (999 on API 26). */
        const val ARTIST_QUERY_CHUNK = 500

        /** The quick picks [snapshot] reads. */
        const val PICK_LIMIT = 25

        /** The genres that get a carousel. */
        const val GENRE_ROWS = 2
    }
}
