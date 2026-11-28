package party.maigo.music.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * Sync bookkeeping, one row per server. [fullSyncGeneration] is the generation stamped on rows written by the
 * last full pass; the sweep removes older rows only once [fullSyncComplete] is true for that pass.
 */
@Entity(
    tableName = "sync_state",
    foreignKeys = [
        ForeignKey(
            entity = ServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["server_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class SyncStateEntity(
    @PrimaryKey @ColumnInfo(name = "server_id") val serverId: String,
    @ColumnInfo(name = "last_full_sync_at") val lastFullSyncAt: Long?,
    @ColumnInfo(name = "last_scan") val lastScan: Long?,
    @ColumnInfo(name = "server_version") val serverVersion: String?,
    @ColumnInfo(name = "extensions_hash") val extensionsHash: String?,
    @ColumnInfo(name = "full_sync_generation") val fullSyncGeneration: Long,
    @ColumnInfo(name = "album_fallback") val albumFallback: Boolean,
    @ColumnInfo(name = "full_sync_complete") val fullSyncComplete: Boolean
)
