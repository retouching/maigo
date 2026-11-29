package party.maigo.music.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.database.entity.PageEntryEntity
import party.maigo.music.core.database.entity.PageFetchEntity

/**
 * The fetch state and the ordered item ids of the pages the screens load (`page_fetches`, `page_entries`), by server
 * and `PageKey` text. The rows the ids point at are written by the caller in the same transaction.
 */
@Suppress("TooManyFunctions") // one Room DAO, with one statement per table
@Dao
abstract class PageDao {
    @Query("SELECT * FROM page_fetches WHERE server_id = :serverId AND page_key = :key")
    abstract suspend fun fetch(serverId: String, key: String): PageFetchEntity?

    @Query("SELECT * FROM page_fetches WHERE server_id = :serverId AND page_key = :key")
    abstract fun observeFetch(serverId: String, key: String): Flow<PageFetchEntity?>

    /** The item ids of [key] in position order. */
    @Query("SELECT item_id FROM page_entries WHERE server_id = :serverId AND page_key = :key ORDER BY position")
    abstract suspend fun entryIds(serverId: String, key: String): List<String>

    /** Replaces every entry of [key] with [ids] from position 0 and stamps its fetch, in one transaction. */
    @Suppress("LongParameterList") // the key, its ids and the three fetch columns
    @Transaction
    open suspend fun replaceEntries(
        serverId: String,
        key: String,
        ids: List<String>,
        fetchedAt: Long,
        nextOffset: Int,
        endReached: Boolean
    ) {
        deleteEntriesFrom(serverId, key, 0)
        upsertEntries(ids.mapIndexed { index, id -> PageEntryEntity(serverId, key, index, id) })
        upsertFetch(PageFetchEntity(serverId, key, fetchedAt, nextOffset, endReached))
    }

    /**
     * Writes [ids] from [startPosition], dropping any entry at or after it (no duplicate where two parts meet), and
     * moves the next offset, keeping the fetch time of the first part. Returns false and writes nothing when [key]
     * has no first part ([replaceEntries]), for example after the cache was cleared.
     */
    @Suppress("LongParameterList") // the key, where the ids start, the ids and the two fetch columns
    @Transaction
    open suspend fun appendEntries(
        serverId: String,
        key: String,
        startPosition: Int,
        ids: List<String>,
        nextOffset: Int,
        endReached: Boolean
    ): Boolean {
        if (updateFetch(serverId, key, nextOffset, endReached) == 0) return false
        deleteEntriesFrom(serverId, key, startPosition)
        upsertEntries(ids.mapIndexed { index, id -> PageEntryEntity(serverId, key, startPosition + index, id) })
        return true
    }

    /** Deletes the fetches and entries of every key of [serverId] that starts with [prefix] (case-sensitive). */
    @Transaction
    open suspend fun deleteKeysWithPrefix(serverId: String, prefix: String) {
        deleteEntriesWithPrefix(serverId, prefix)
        deleteFetchesWithPrefix(serverId, prefix)
    }

    @Upsert
    protected abstract suspend fun upsertFetch(fetch: PageFetchEntity)

    @Upsert
    protected abstract suspend fun upsertEntries(entries: List<PageEntryEntity>)

    @Query(
        "UPDATE page_fetches SET next_offset = :nextOffset, end_reached = :endReached " +
            "WHERE server_id = :serverId AND page_key = :key"
    )
    protected abstract suspend fun updateFetch(serverId: String, key: String, nextOffset: Int, endReached: Boolean): Int

    @Query("DELETE FROM page_entries WHERE server_id = :serverId AND page_key = :key AND position >= :from")
    protected abstract suspend fun deleteEntriesFrom(serverId: String, key: String, from: Int)

    // substr() rather than LIKE: LIKE ignores ASCII case and gives '%' and '_' a meaning.
    @Query(
        "DELETE FROM page_entries WHERE server_id = :serverId AND substr(page_key, 1, length(:prefix)) = :prefix"
    )
    protected abstract suspend fun deleteEntriesWithPrefix(serverId: String, prefix: String)

    @Query(
        "DELETE FROM page_fetches WHERE server_id = :serverId AND substr(page_key, 1, length(:prefix)) = :prefix"
    )
    protected abstract suspend fun deleteFetchesWithPrefix(serverId: String, prefix: String)
}
