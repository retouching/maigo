package party.maigo.music.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * A track of one server's catalog. There is no server file path column on purpose: it is personal and useless
 * to the app. `*_norm` columns hold the search-normalized texts. Times are epoch millis.
 */
@Entity(
    tableName = "tracks",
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
        Index(value = ["server_id", "album_id"]),
        Index(value = ["server_id", "starred_at"]),
        Index(value = ["server_id", "played_at"]),
        Index(value = ["server_id", "play_count"]),
        // The library sorts (A-Z, latest added, newest year), each ended by id so the index serves the whole ORDER BY.
        Index(value = ["server_id", "title_norm", "id"]),
        Index(value = ["server_id", "created_at", "id"]),
        Index(
            value = ["server_id", "year", "title_norm", "id"],
            orders = [Index.Order.ASC, Index.Order.DESC, Index.Order.ASC, Index.Order.ASC]
        )
    ]
)
data class TrackEntity(
    @ColumnInfo(name = "server_id") val serverId: String,
    val id: String,
    @ColumnInfo(name = "album_id") val albumId: String?,
    val title: String,
    @ColumnInfo(name = "title_norm") val titleNorm: String,
    @ColumnInfo(name = "sort_title") val sortTitle: String?,
    @ColumnInfo(name = "display_artist") val displayArtist: String,
    @ColumnInfo(name = "display_artist_norm") val displayArtistNorm: String,
    @ColumnInfo(name = "track_number") val trackNumber: Int?,
    @ColumnInfo(name = "disc_number") val discNumber: Int?,
    val year: Int?,
    val genre: String?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "bit_rate") val bitRate: Int?,
    val suffix: String?,
    @ColumnInfo(name = "content_type") val contentType: String?,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long?,
    @ColumnInfo(name = "play_count") val playCount: Int,
    @ColumnInfo(name = "played_at") val playedAt: Long?,
    @ColumnInfo(name = "starred_at") val starredAt: Long?,
    @ColumnInfo(name = "cover_art_id") val coverArtId: String?,
    @ColumnInfo(name = "replay_gain_track_db") val replayGainTrackDb: Double?,
    @ColumnInfo(name = "replay_gain_album_db") val replayGainAlbumDb: Double?,
    @ColumnInfo(name = "replay_gain_track_peak") val replayGainTrackPeak: Double?,
    @ColumnInfo(name = "replay_gain_album_peak") val replayGainAlbumPeak: Double?,
    @ColumnInfo(name = "music_brainz_id") val musicBrainzId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long?,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long
)
