package party.maigo.music.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.database.entity.RecentSearchEntity

/** The recent searches of each server: at most [MAX_RECENT], latest first. */
@Dao
abstract class RecentSearchDao {
    /** The [limit] latest searches of [serverId]. */
    @Query(
        "SELECT * FROM recent_searches WHERE server_id = :serverId ORDER BY searched_at DESC, query_norm LIMIT :limit"
    )
    abstract fun observe(serverId: String, limit: Int = MAX_RECENT): Flow<List<RecentSearchEntity>>

    /**
     * Records [query] (normalized as [queryNorm]) as searched at [now], replacing the line of the same normalized
     * query, then drops the lines beyond the [MAX_RECENT] latest of [serverId], in one transaction.
     */
    @Transaction
    open suspend fun record(serverId: String, query: String, queryNorm: String, now: Long) {
        upsert(RecentSearchEntity(serverId, queryNorm, query, now))
        trim(serverId, MAX_RECENT)
    }

    @Query("DELETE FROM recent_searches WHERE server_id = :serverId AND query_norm = :queryNorm")
    abstract suspend fun delete(serverId: String, queryNorm: String)

    @Query("DELETE FROM recent_searches WHERE server_id = :serverId")
    abstract suspend fun clear(serverId: String)

    @Upsert
    protected abstract suspend fun upsert(line: RecentSearchEntity)

    @Query(
        """
        DELETE FROM recent_searches WHERE server_id = :serverId AND query_norm NOT IN (
            SELECT query_norm FROM recent_searches WHERE server_id = :serverId
            ORDER BY searched_at DESC, query_norm LIMIT :keep
        )
        """
    )
    protected abstract suspend fun trim(serverId: String, keep: Int)

    companion object {
        const val MAX_RECENT = 10
    }
}
