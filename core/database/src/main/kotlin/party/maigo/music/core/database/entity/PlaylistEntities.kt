package party.maigo.music.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * A playlist of one server. There is no comment column on purpose: it can hold URLs and personal notes.
 * [ownerName] is a server account name and never goes to logs.
 */
@Entity(
    tableName = "playlists",
    primaryKeys = ["server_id", "id"],
    foreignKeys = [
        ForeignKey(
            entity = ServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["server_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class PlaylistEntity(
    @ColumnInfo(name = "server_id") val serverId: String,
    val id: String,
    val name: String,
    @ColumnInfo(name = "owner_name") val ownerName: String?,
    @ColumnInfo(name = "is_public") val isPublic: Boolean,
    @ColumnInfo(name = "song_count") val songCount: Int,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "changed_at") val changedAt: Long?,
    @ColumnInfo(name = "cover_art_id") val coverArtId: String?,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long
)

/** One entry of a playlist, in order. Removed with its playlist. */
@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["server_id", "playlist_id", "position"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["server_id", "id"],
            childColumns = ["server_id", "playlist_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["server_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["server_id", "track_id"])]
)
data class PlaylistTrackEntity(
    @ColumnInfo(name = "server_id") val serverId: String,
    @ColumnInfo(name = "playlist_id") val playlistId: String,
    val position: Int,
    @ColumnInfo(name = "track_id") val trackId: String
)
