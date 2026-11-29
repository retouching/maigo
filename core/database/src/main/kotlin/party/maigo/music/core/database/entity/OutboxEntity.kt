package party.maigo.music.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/** The stored values of [OutboxEntity.kind]: the catalog rows that carry a `starred_at`. */
object StarKind {
    const val TRACK = "track"
    const val ALBUM = "album"
    const val ARTIST = "artist"
}

/**
 * A favorite change not yet sent to the server, one line per item: the last wanted state wins.
 *
 * [starred] is the wanted state. [previousStarredAt] is the item's `starred_at` before the first pending action,
 * kept while the line is rewritten, so a refusal can restore it. [createdAt] (epoch millis) changes on every rewrite:
 * a sender deletes the line only if it still has the [createdAt] it sent.
 */
@Entity(
    tableName = "outbox",
    primaryKeys = ["server_id", "kind", "remote_id"],
    foreignKeys = [
        ForeignKey(
            entity = ServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["server_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["server_id", "created_at"])]
)
data class OutboxEntity(
    @ColumnInfo(name = "server_id") val serverId: String,
    val kind: String,
    @ColumnInfo(name = "remote_id") val remoteId: String,
    val starred: Boolean,
    @ColumnInfo(name = "previous_starred_at") val previousStarredAt: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

/** Identifies one pending item of a server: a [StarKind] value and the server's id. */
data class OutboxKey(val kind: String, @ColumnInfo(name = "remote_id") val remoteId: String)
