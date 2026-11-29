package party.maigo.music.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * One recent search of a server. [queryNorm] (the search-normalized [query]) is the key, so two spellings of the same
 * search are one line holding the last [query] typed. [searchedAt] is in epoch millis.
 */
@Entity(
    tableName = "recent_searches",
    primaryKeys = ["server_id", "query_norm"],
    foreignKeys = [
        ForeignKey(
            entity = ServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["server_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["server_id", "searched_at"])]
)
data class RecentSearchEntity(
    @ColumnInfo(name = "server_id") val serverId: String,
    @ColumnInfo(name = "query_norm") val queryNorm: String,
    val query: String,
    @ColumnInfo(name = "searched_at") val searchedAt: Long
)
