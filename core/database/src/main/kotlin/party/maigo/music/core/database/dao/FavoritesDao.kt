package party.maigo.music.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.PageFetchEntity
import party.maigo.music.core.database.entity.PageKey
import party.maigo.music.core.database.entity.StarKind

/** An artist a starred track points to: [id] and the cached [name] (null when the artist row is not cached). */
data class LinkedArtistRow(
    @ColumnInfo(name = "owner_id") val ownerId: String,
    @ColumnInfo(name = "artist_id") val artistId: String,
    val name: String?
)

/** The name of a linked artist as the lists show it: empty when the cache does not know it. */
data class LinkedArtist(val id: String, val name: String)

/** One starred track of the favorites list. [pending] is true while its change waits in the `outbox`. */
data class FavoriteTrackRaw(
    val id: String,
    val title: String,
    @ColumnInfo(name = "display_artist") val displayArtist: String,
    @ColumnInfo(name = "album_id") val albumId: String?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "cover_art_id") val coverArtId: String?,
    @ColumnInfo(name = "starred_at") val starredAt: Long,
    val pending: Boolean
)

/**
 * A starred track with [artists]: its own `ARTIST` links, else the `ALBUM_ARTIST` links of its album, in position
 * order.
 */
data class FavoriteTrackRow(
    val id: String,
    val title: String,
    val displayArtist: String,
    val albumId: String?,
    val durationMs: Long,
    val coverArtId: String?,
    val starredAt: Long,
    val pending: Boolean,
    val artists: List<LinkedArtist> = emptyList()
)

/** One starred album of the favorites grid. [pending] is true while its change waits in the `outbox`. */
data class FavoriteAlbumRow(
    val id: String,
    val name: String,
    @ColumnInfo(name = "display_artist") val displayArtist: String,
    val year: Int?,
    @ColumnInfo(name = "cover_art_id") val coverArtId: String?,
    @ColumnInfo(name = "starred_at") val starredAt: Long,
    val pending: Boolean,
    @ColumnInfo(name = "artist_id") val artistId: String?
)

/** One starred artist of the favorites list. [pending] is true while its change waits in the `outbox`. */
data class FavoriteArtistRow(
    val id: String,
    val name: String,
    @ColumnInfo(name = "album_count") val albumCount: Int,
    @ColumnInfo(name = "cover_art_id") val coverArtId: String?,
    @ColumnInfo(name = "starred_at") val starredAt: Long,
    val pending: Boolean
)

/** How many rows of one kind are starred and their total duration (0 for artists). */
data class FavoritesTotals(val count: Int, @ColumnInfo(name = "duration_ms") val durationMs: Long)

/**
 * The star of one item: [starred] is the state of its pending line when it has one (the row may be missing), else
 * whether its row has a `starred_at`.
 */
data class StarStateRow(val starred: Boolean, val pending: Boolean)

/**
 * Reads of the favorites (`starred_at IS NOT NULL`) with their pending flag, and the write of a favorites refresh.
 * `kind` is a [StarKind] value; any other value is refused with [IllegalArgumentException]. Every flow re-runs when
 * the catalog table or the `outbox` changes.
 */
@Suppress("TooManyFunctions") // one Room DAO, with one statement per kind and order
@Dao
abstract class FavoritesDao : CatalogRowsWriter() {
    /**
     * The starred tracks of [serverId], by normalized title when [byName], else latest star first, each with its
     * artists. The links are read by their own flows, so a change of a link also re-emits the list.
     */
    open fun observeTracks(serverId: String, byName: Boolean): Flow<List<FavoriteTrackRow>> = combine(
        if (byName) tracksByName(serverId) else tracksByDate(serverId),
        trackLinks(serverId),
        albumLinksOfTracks(serverId)
    ) { tracks, own, fromAlbum ->
        val ownBy = own.groupBy { it.ownerId }
        val albumBy = fromAlbum.groupBy { it.ownerId }
        tracks.map { track ->
            val links = ownBy[track.id] ?: track.albumId?.let { albumBy[it] }.orEmpty()
            FavoriteTrackRow(
                id = track.id,
                title = track.title,
                displayArtist = track.displayArtist,
                albumId = track.albumId,
                durationMs = track.durationMs,
                coverArtId = track.coverArtId,
                starredAt = track.starredAt,
                pending = track.pending,
                artists = links.map { LinkedArtist(it.artistId, it.name.orEmpty()) }
            )
        }
    }.distinctUntilChanged()

    /** The starred albums of [serverId], by normalized name when [byName], else latest star first. */
    open fun observeAlbums(serverId: String, byName: Boolean): Flow<List<FavoriteAlbumRow>> =
        if (byName) albumsByName(serverId) else albumsByDate(serverId)

    /** The starred artists of [serverId], by normalized name when [byName], else latest star first. */
    open fun observeArtists(serverId: String, byName: Boolean): Flow<List<FavoriteArtistRow>> =
        if (byName) artistsByName(serverId) else artistsByDate(serverId)

    /** The count and total duration of the starred rows of [kind]. */
    open fun observeTotals(serverId: String, kind: String): Flow<FavoritesTotals> = when (kind) {
        StarKind.TRACK -> trackTotals(serverId)
        StarKind.ALBUM -> albumTotals(serverId)
        StarKind.ARTIST -> artistTotals(serverId)
        else -> unknownKind()
    }

    /** The star of one item; always emits, even when the row is missing. */
    open fun observeState(serverId: String, kind: String, id: String): Flow<StarStateRow> = when (kind) {
        StarKind.TRACK -> trackState(serverId, id)
        StarKind.ALBUM -> albumState(serverId, id)
        StarKind.ARTIST -> artistState(serverId, id)
        else -> unknownKind()
    }

    /**
     * Writes a favorites refresh in one transaction: every star of [serverId] is cleared, the starred rows are
     * upserted, the pending `outbox` lines are applied again ([PendingStars]) so a refresh never undoes them, and
     * the [PageKey.FAVORITES] page is stamped [fetchedAt]. Albums and tracks are written like every catalog row
     * ([CatalogRowsWriter]: artist and genre links, a track without an album keeps its stored one). When not [fresh]
     * (the answer may be older than a change the server took meanwhile), the rows are written but the page's stamp is
     * deleted, so the next open fetches again.
     */
    @Suppress("LongParameterList") // the server, the three kinds of rows and the stamp
    @Transaction
    open suspend fun writeStarred(
        serverId: String,
        artists: List<ArtistEntity>,
        albums: List<AlbumWrite>,
        tracks: List<TrackWrite>,
        fetchedAt: Long,
        fresh: Boolean = true
    ) {
        clearStarredTracks(serverId)
        clearStarredAlbums(serverId)
        clearStarredArtists(serverId)
        upsertArtists(artists.distinctBy { it.id })
        writeAlbumRows(serverId, albums.distinctBy { it.album.id })
        writeTrackRows(serverId, tracks.distinctBy { it.track.id })
        applyPendingStars(serverId)
        if (fresh) {
            upsertFetch(PageFetchEntity(serverId, PageKey.FAVORITES, fetchedAt, nextOffset = 0, endReached = true))
        } else {
            deleteFetch(serverId, PageKey.FAVORITES)
        }
    }

    /** True while the favorites page has a stamp: the favorites were fetched, so an empty list is really empty. */
    open fun observeFetched(serverId: String): Flow<Boolean> = fetchStamped(serverId)

    @Query(
        "SELECT EXISTS(SELECT 1 FROM page_fetches WHERE server_id = :serverId AND page_key = '${PageKey.FAVORITES}')"
    )
    protected abstract fun fetchStamped(serverId: String): Flow<Boolean>

    @Query("$TRACK_COLUMNS ORDER BY t.starred_at DESC, t.id")
    protected abstract fun tracksByDate(serverId: String): Flow<List<FavoriteTrackRaw>>

    @Query("$TRACK_COLUMNS ORDER BY t.title_norm, t.id")
    protected abstract fun tracksByName(serverId: String): Flow<List<FavoriteTrackRaw>>

    @Query(
        "SELECT l.owner_id AS owner_id, l.artist_id AS artist_id, r.name AS name FROM track_artists AS l " +
            "LEFT JOIN artists AS r ON r.server_id = l.server_id AND r.id = l.artist_id " +
            "WHERE l.server_id = :serverId AND l.role = 'ARTIST' AND l.owner_id IN " +
            "(SELECT id FROM tracks WHERE server_id = :serverId AND starred_at IS NOT NULL) " +
            "ORDER BY l.owner_id, l.position"
    )
    protected abstract fun trackLinks(serverId: String): Flow<List<LinkedArtistRow>>

    @Query(
        "SELECT l.owner_id AS owner_id, l.artist_id AS artist_id, r.name AS name FROM album_artists AS l " +
            "LEFT JOIN artists AS r ON r.server_id = l.server_id AND r.id = l.artist_id " +
            "WHERE l.server_id = :serverId AND l.role = 'ALBUM_ARTIST' AND l.owner_id IN " +
            "(SELECT album_id FROM tracks WHERE server_id = :serverId AND starred_at IS NOT NULL " +
            "AND album_id IS NOT NULL) ORDER BY l.owner_id, l.position"
    )
    protected abstract fun albumLinksOfTracks(serverId: String): Flow<List<LinkedArtistRow>>

    @Query("$ALBUM_COLUMNS ORDER BY a.starred_at DESC, a.id")
    protected abstract fun albumsByDate(serverId: String): Flow<List<FavoriteAlbumRow>>

    @Query("$ALBUM_COLUMNS ORDER BY a.name_norm, a.id")
    protected abstract fun albumsByName(serverId: String): Flow<List<FavoriteAlbumRow>>

    @Query("$ARTIST_COLUMNS ORDER BY r.starred_at DESC, r.id")
    protected abstract fun artistsByDate(serverId: String): Flow<List<FavoriteArtistRow>>

    @Query("$ARTIST_COLUMNS ORDER BY r.name_norm, r.id")
    protected abstract fun artistsByName(serverId: String): Flow<List<FavoriteArtistRow>>

    @Query(
        "SELECT COUNT(*) AS count, COALESCE(SUM(duration_ms), 0) AS duration_ms FROM tracks " +
            "WHERE server_id = :serverId AND starred_at IS NOT NULL"
    )
    protected abstract fun trackTotals(serverId: String): Flow<FavoritesTotals>

    @Query(
        "SELECT COUNT(*) AS count, COALESCE(SUM(duration_ms), 0) AS duration_ms FROM albums " +
            "WHERE server_id = :serverId AND starred_at IS NOT NULL"
    )
    protected abstract fun albumTotals(serverId: String): Flow<FavoritesTotals>

    @Query(
        "SELECT COUNT(*) AS count, 0 AS duration_ms FROM artists " +
            "WHERE server_id = :serverId AND starred_at IS NOT NULL"
    )
    protected abstract fun artistTotals(serverId: String): Flow<FavoritesTotals>

    @Query(
        "SELECT COALESCE(" +
            "(SELECT starred FROM outbox WHERE server_id = :serverId AND kind = 'track' AND remote_id = :id), " +
            "EXISTS(SELECT 1 FROM tracks WHERE server_id = :serverId AND id = :id AND starred_at IS NOT NULL)" +
            ") AS starred, " +
            "EXISTS(SELECT 1 FROM outbox WHERE server_id = :serverId AND kind = 'track' AND remote_id = :id) " +
            "AS pending"
    )
    protected abstract fun trackState(serverId: String, id: String): Flow<StarStateRow>

    @Query(
        "SELECT COALESCE(" +
            "(SELECT starred FROM outbox WHERE server_id = :serverId AND kind = 'album' AND remote_id = :id), " +
            "EXISTS(SELECT 1 FROM albums WHERE server_id = :serverId AND id = :id AND starred_at IS NOT NULL)" +
            ") AS starred, " +
            "EXISTS(SELECT 1 FROM outbox WHERE server_id = :serverId AND kind = 'album' AND remote_id = :id) " +
            "AS pending"
    )
    protected abstract fun albumState(serverId: String, id: String): Flow<StarStateRow>

    @Query(
        "SELECT COALESCE(" +
            "(SELECT starred FROM outbox WHERE server_id = :serverId AND kind = 'artist' AND remote_id = :id), " +
            "EXISTS(SELECT 1 FROM artists WHERE server_id = :serverId AND id = :id AND starred_at IS NOT NULL)" +
            ") AS starred, " +
            "EXISTS(SELECT 1 FROM outbox WHERE server_id = :serverId AND kind = 'artist' AND remote_id = :id) " +
            "AS pending"
    )
    protected abstract fun artistState(serverId: String, id: String): Flow<StarStateRow>

    @Upsert
    protected abstract suspend fun upsertFetch(fetch: PageFetchEntity)

    @Query("DELETE FROM page_fetches WHERE server_id = :serverId AND page_key = :key")
    protected abstract suspend fun deleteFetch(serverId: String, key: String)

    @Query("UPDATE tracks SET starred_at = NULL WHERE server_id = :serverId AND starred_at IS NOT NULL")
    protected abstract suspend fun clearStarredTracks(serverId: String)

    @Query("UPDATE albums SET starred_at = NULL WHERE server_id = :serverId AND starred_at IS NOT NULL")
    protected abstract suspend fun clearStarredAlbums(serverId: String)

    @Query("UPDATE artists SET starred_at = NULL WHERE server_id = :serverId AND starred_at IS NOT NULL")
    protected abstract suspend fun clearStarredArtists(serverId: String)

    private fun unknownKind(): Nothing = throw IllegalArgumentException("Unknown star kind")

    private companion object {
        const val TRACK_COLUMNS =
            "SELECT t.id, t.title, t.display_artist, t.album_id, t.duration_ms, t.cover_art_id, t.starred_at, " +
                "EXISTS(SELECT 1 FROM outbox AS o WHERE o.server_id = t.server_id AND o.kind = 'track' " +
                "AND o.remote_id = t.id) AS pending " +
                "FROM tracks AS t WHERE t.server_id = :serverId AND t.starred_at IS NOT NULL"

        const val ALBUM_COLUMNS =
            "SELECT a.id, a.name, a.display_artist, a.year, a.cover_art_id, a.starred_at, " +
                "(SELECT l.artist_id FROM album_artists AS l WHERE l.server_id = a.server_id AND l.owner_id = a.id " +
                "AND l.role = 'ALBUM_ARTIST' ORDER BY l.position LIMIT 1) AS artist_id, " +
                "EXISTS(SELECT 1 FROM outbox AS o WHERE o.server_id = a.server_id AND o.kind = 'album' " +
                "AND o.remote_id = a.id) AS pending " +
                "FROM albums AS a WHERE a.server_id = :serverId AND a.starred_at IS NOT NULL"

        const val ARTIST_COLUMNS =
            "SELECT r.id, r.name, r.album_count, r.cover_art_id, r.starred_at, " +
                "EXISTS(SELECT 1 FROM outbox AS o WHERE o.server_id = r.server_id AND o.kind = 'artist' " +
                "AND o.remote_id = r.id) AS pending " +
                "FROM artists AS r WHERE r.server_id = :serverId AND r.starred_at IS NOT NULL"
    }
}
