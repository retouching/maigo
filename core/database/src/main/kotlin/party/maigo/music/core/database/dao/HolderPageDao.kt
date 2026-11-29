package party.maigo.music.core.database.dao

import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.entity.PageEntryEntity
import party.maigo.music.core.database.entity.PageFetchEntity
import party.maigo.music.core.database.observe

/** [PageDao] bound to whatever database [holder] currently holds. Flows restart on its generation. */
@Suppress("TooManyFunctions") // mirrors every PageDao method
class HolderPageDao(private val holder: MaigoDatabaseHolder) : PageDao() {
    private val delegate: PageDao get() = holder.database.pageDao()

    override suspend fun fetch(serverId: String, key: String): PageFetchEntity? = delegate.fetch(serverId, key)

    override fun observeFetch(serverId: String, key: String): Flow<PageFetchEntity?> =
        holder.observe { it.pageDao().observeFetch(serverId, key) }

    override suspend fun entryIds(serverId: String, key: String): List<String> = delegate.entryIds(serverId, key)

    override suspend fun replaceEntries(
        serverId: String,
        key: String,
        ids: List<String>,
        fetchedAt: Long,
        nextOffset: Int,
        endReached: Boolean
    ) = delegate.replaceEntries(serverId, key, ids, fetchedAt, nextOffset, endReached)

    override suspend fun appendEntries(
        serverId: String,
        key: String,
        startPosition: Int,
        ids: List<String>,
        nextOffset: Int,
        endReached: Boolean
    ): Boolean = delegate.appendEntries(serverId, key, startPosition, ids, nextOffset, endReached)

    override suspend fun deleteKeysWithPrefix(serverId: String, prefix: String) =
        delegate.deleteKeysWithPrefix(serverId, prefix)

    // Protected primitives are only reached through the delegate's own transactions.
    override suspend fun upsertFetch(fetch: PageFetchEntity) = error(UNUSED)

    override suspend fun upsertEntries(entries: List<PageEntryEntity>) = error(UNUSED)

    override suspend fun updateFetch(serverId: String, key: String, nextOffset: Int, endReached: Boolean): Int =
        error(UNUSED)

    override suspend fun deleteEntriesFrom(serverId: String, key: String, from: Int) = error(UNUSED)

    override suspend fun deleteEntriesWithPrefix(serverId: String, prefix: String) = error(UNUSED)

    override suspend fun deleteFetchesWithPrefix(serverId: String, prefix: String) = error(UNUSED)

    private companion object {
        const val UNUSED = "Internal DAO primitive, not reachable through the holder"
    }
}
