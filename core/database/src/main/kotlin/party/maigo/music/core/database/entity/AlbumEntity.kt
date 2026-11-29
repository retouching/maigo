package party.maigo.music.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/** An album of one server's catalog. `*_norm` columns hold the search-normalized texts. Times are epoch millis. */
@Entity(
    tableName = "albums",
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
        Index(value = ["server_id", "starred_at"]),
        Index(value = ["server_id", "played_at"]),
        Index(value = ["server_id", "play_count"]),
        // The library sorts (A-Z, latest added, newest year), each ended by id so the index serves the whole ORDER BY.
        Index(value = ["server_id", "name_norm", "id"]),
        Index(value = ["server_id", "created_at", "id"]),
        Index(
            value = ["server_id", "year", "name_norm", "id"],
            orders = [Index.Order.ASC, Index.Order.DESC, Index.Order.ASC, Index.Order.ASC]
        )
    ]
)
data class AlbumEntity(
    @ColumnInfo(name = "server_id") val serverId: String,
    val id: String,
    val name: String,
    @ColumnInfo(name = "name_norm") val nameNorm: String,
    @ColumnInfo(name = "sort_name") val sortName: String?,
    @ColumnInfo(name = "display_artist") val displayArtist: String,
    @ColumnInfo(name = "display_artist_norm") val displayArtistNorm: String,
    val year: Int?,
    val genre: String?,
    @ColumnInfo(name = "song_count") val songCount: Int,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "play_count") val playCount: Int,
    @ColumnInfo(name = "played_at") val playedAt: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long?,
    @ColumnInfo(name = "starred_at") val starredAt: Long?,
    @ColumnInfo(name = "cover_art_id") val coverArtId: String?,
    @ColumnInfo(name = "music_brainz_id") val musicBrainzId: String?,
    @ColumnInfo(name = "is_compilation") val isCompilation: Boolean,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long
)
