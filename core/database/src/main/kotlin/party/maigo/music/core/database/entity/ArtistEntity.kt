package party.maigo.music.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * An artist of one server's catalog. [roles] holds the server's `roles` joined by commas.
 * [nameNorm] is the search-normalized [name], kept up to date by the sync.
 */
@Entity(
    tableName = "artists",
    primaryKeys = ["server_id", "id"],
    foreignKeys = [
        ForeignKey(
            entity = ServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["server_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["server_id", "sync_generation"]),
        Index(value = ["server_id", "name_norm"]),
        Index(value = ["server_id", "starred_at"])
    ]
)
data class ArtistEntity(
    @ColumnInfo(name = "server_id") val serverId: String,
    val id: String,
    val name: String,
    @ColumnInfo(name = "name_norm") val nameNorm: String,
    @ColumnInfo(name = "sort_name") val sortName: String?,
    @ColumnInfo(name = "album_count") val albumCount: Int,
    @ColumnInfo(name = "starred_at") val starredAt: Long?,
    @ColumnInfo(name = "cover_art_id") val coverArtId: String?,
    @ColumnInfo(name = "music_brainz_id") val musicBrainzId: String?,
    val roles: String,
    @ColumnInfo(name = "sync_generation") val syncGeneration: Long
)
