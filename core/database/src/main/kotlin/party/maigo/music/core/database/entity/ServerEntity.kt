package party.maigo.music.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Metadata of a configured server. The URL, username and password never live in Room: they stay
 * in the Keystore-backed `SecretStore`.
 */
@Entity(tableName = "servers")
data class ServerEntity(
    @PrimaryKey val id: String,
    val type: String,
    val name: String,
    @ColumnInfo(name = "server_type") val serverType: String?,
    @ColumnInfo(name = "server_version") val serverVersion: String?,
    @ColumnInfo(name = "api_version") val apiVersion: String,
    @ColumnInfo(name = "open_subsonic") val openSubsonic: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long
)
