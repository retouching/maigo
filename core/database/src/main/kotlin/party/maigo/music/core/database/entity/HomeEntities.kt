package party.maigo.music.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/** The stored values of [HomeListEntity.list]. */
object HomeListType {
    const val RECENT = "recent"
    const val FREQUENT = "frequent"
    const val NEWEST = "newest"
    const val RANDOM = "random"

    /** The quick picks: tracks, not albums. Its header stamps the fetch; the tracks sit in `page_entries`. */
    const val PICKS = "picks"

    /** The newest albums of the most played artists. */
    const val LATEST = "latest"

    /** Prefix of the rows of one genre, followed by the genre name ([genre]). */
    const val GENRE = "genre:"

    fun genre(name: String) = "$GENRE$name"
}

/**
 * One home list of one server (a [HomeListType] value) and when it was last fetched, in epoch millis.
 * Its albums are the [HomeListEntryEntity] rows with the same `server_id` and `list`; the tracks of
 * [HomeListType.PICKS] are the `page_entries` under `PageKey.HOME_PICKS`.
 */
@Entity(
    tableName = "home_lists",
    primaryKeys = ["server_id", "list"],
    foreignKeys = [
        ForeignKey(
            entity = ServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["server_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class HomeListEntity(
    @ColumnInfo(name = "server_id") val serverId: String,
    val list: String,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long
)

/**
 * One album of a home list, at [position]. There is no foreign key to `albums` on purpose: the album row and its
 * entry are written in the same transaction.
 */
@Entity(
    tableName = "home_list_entries",
    primaryKeys = ["server_id", "list", "position"],
    foreignKeys = [
        ForeignKey(
            entity = ServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["server_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["server_id", "album_id"])]
)
data class HomeListEntryEntity(
    @ColumnInfo(name = "server_id") val serverId: String,
    val list: String,
    val position: Int,
    @ColumnInfo(name = "album_id") val albumId: String
)
