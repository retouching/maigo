package party.maigo.music.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * Builds the `page_key` texts of [PageFetchEntity] and [PageEntryEntity]. A key holds server ids or a genre name:
 * never log it.
 */
object PageKey {
    const val FAVORITES = "favorites"
    const val HOME_ARTISTS = "home:artists"

    /** The track ids of the home quick picks, in order. A track listed here keeps its row when its album drops it. */
    const val HOME_PICKS = "home:picks"
    const val LIBRARY_PREFIX = "library:"
    const val GENRES = "genres"

    /** Every artist of the library (`getArtists`), loaded in one call. */
    const val LIBRARY_ARTISTS = "${LIBRARY_PREFIX}artists"

    /** Every playlist of the account (`getPlaylists`), loaded in one call. */
    const val LIBRARY_PLAYLISTS = "${LIBRARY_PREFIX}playlists"

    /** The prefix of the library track lists: a track listed under it keeps its row when its album drops it. */
    const val LIBRARY_TRACKS_PREFIX = "${LIBRARY_PREFIX}tracks:"

    fun album(id: String) = "album:$id"

    fun artist(id: String) = "artist:$id"

    fun playlist(id: String) = "playlist:$id"

    /** One list of the library tab: [kind] (albums, artists…) read from [source] (a server list, a genre…). */
    fun library(kind: String, source: String) = "$LIBRARY_PREFIX$kind:$source"
}

/**
 * When one page of a server ([pageKey], a [PageKey] text) was last fetched (epoch millis), the server offset its
 * next part starts at, and whether the server has no more.
 */
@Entity(
    tableName = "page_fetches",
    primaryKeys = ["server_id", "page_key"],
    foreignKeys = [
        ForeignKey(
            entity = ServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["server_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class PageFetchEntity(
    @ColumnInfo(name = "server_id") val serverId: String,
    @ColumnInfo(name = "page_key") val pageKey: String,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long,
    @ColumnInfo(name = "next_offset") val nextOffset: Int,
    @ColumnInfo(name = "end_reached") val endReached: Boolean
)

/**
 * One item of a page, at [position], in the server's order. [itemId] is the id of a row whose table depends on the
 * key. There is no foreign key to that row on purpose: the rows and their entries are written in the same
 * transaction.
 */
@Entity(
    tableName = "page_entries",
    primaryKeys = ["server_id", "page_key", "position"],
    foreignKeys = [
        ForeignKey(
            entity = ServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["server_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["server_id", "page_key", "item_id"])]
)
data class PageEntryEntity(
    @ColumnInfo(name = "server_id") val serverId: String,
    @ColumnInfo(name = "page_key") val pageKey: String,
    val position: Int,
    @ColumnInfo(name = "item_id") val itemId: String
)
