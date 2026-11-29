package party.maigo.music.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/*
 * Link rows between a track or an album (the owner) and its artists or genres. They are rewritten with their
 * owner by the sync. `role` is an `ArtistRole` name.
 */

@Entity(
    tableName = "track_artists",
    primaryKeys = ["server_id", "owner_id", "role", "position"],
    foreignKeys = [
        ForeignKey(
            entity = ServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["server_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["server_id", "artist_id"])]
)
data class TrackArtistEntity(
    @ColumnInfo(name = "server_id") val serverId: String,
    @ColumnInfo(name = "owner_id") val ownerId: String,
    @ColumnInfo(name = "artist_id") val artistId: String,
    val role: String,
    val position: Int
)

@Entity(
    tableName = "album_artists",
    primaryKeys = ["server_id", "owner_id", "role", "position"],
    foreignKeys = [
        ForeignKey(
            entity = ServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["server_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["server_id", "artist_id"])]
)
data class AlbumArtistEntity(
    @ColumnInfo(name = "server_id") val serverId: String,
    @ColumnInfo(name = "owner_id") val ownerId: String,
    @ColumnInfo(name = "artist_id") val artistId: String,
    val role: String,
    val position: Int
)

/**
 * A genre of one server's catalog; [id] is the genre name as the server sends it. [albumCount] and [songCount] are
 * the server's counts (`getGenres`), 0 until that list is fetched.
 */
@Entity(
    tableName = "genres",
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
data class GenreEntity(
    @ColumnInfo(name = "server_id") val serverId: String,
    val id: String,
    @ColumnInfo(name = "album_count", defaultValue = "0") val albumCount: Int = 0,
    @ColumnInfo(name = "song_count", defaultValue = "0") val songCount: Int = 0
)

@Entity(
    tableName = "track_genres",
    primaryKeys = ["server_id", "owner_id", "genre_id"],
    foreignKeys = [
        ForeignKey(
            entity = ServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["server_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["server_id", "genre_id"])]
)
data class TrackGenreEntity(
    @ColumnInfo(name = "server_id") val serverId: String,
    @ColumnInfo(name = "owner_id") val ownerId: String,
    @ColumnInfo(name = "genre_id") val genreId: String
)

@Entity(
    tableName = "album_genres",
    primaryKeys = ["server_id", "owner_id", "genre_id"],
    foreignKeys = [
        ForeignKey(
            entity = ServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["server_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["server_id", "genre_id"])]
)
data class AlbumGenreEntity(
    @ColumnInfo(name = "server_id") val serverId: String,
    @ColumnInfo(name = "owner_id") val ownerId: String,
    @ColumnInfo(name = "genre_id") val genreId: String
)
