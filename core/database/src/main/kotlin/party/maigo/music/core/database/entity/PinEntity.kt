package party.maigo.music.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/** The stored values of [PinEntity.kind]. */
object PinKind {
    const val ALBUM = "album"
    const val ARTIST = "artist"
    const val PLAYLIST = "playlist"
}

/**
 * An item pinned at the top of the library, local to the app (Subsonic has no pins). [name], [subtitle] and
 * [coverArtId] are copies taken when pinning, so a pin survives the clearing of the catalog cache. [pinnedAt] is in
 * epoch millis.
 */
@Entity(
    tableName = "pins",
    primaryKeys = ["server_id", "kind", "remote_id"],
    foreignKeys = [
        ForeignKey(
            entity = ServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["server_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["server_id", "pinned_at"])]
)
data class PinEntity(
    @ColumnInfo(name = "server_id") val serverId: String,
    val kind: String,
    @ColumnInfo(name = "remote_id") val remoteId: String,
    val name: String,
    val subtitle: String?,
    @ColumnInfo(name = "cover_art_id") val coverArtId: String?,
    @ColumnInfo(name = "pinned_at") val pinnedAt: Long
)
