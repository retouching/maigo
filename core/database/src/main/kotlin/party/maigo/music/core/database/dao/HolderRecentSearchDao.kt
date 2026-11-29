package party.maigo.music.core.database.dao

import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.entity.RecentSearchEntity
import party.maigo.music.core.database.observe

/** [RecentSearchDao] bound to whatever database [holder] currently holds. Flows restart on its generation. */
class HolderRecentSearchDao(private val holder: MaigoDatabaseHolder) : RecentSearchDao() {
    private val delegate: RecentSearchDao get() = holder.database.recentSearchDao()

    override fun observe(serverId: String, limit: Int): Flow<List<RecentSearchEntity>> =
        holder.observe { it.recentSearchDao().observe(serverId, limit) }

    override suspend fun record(serverId: String, query: String, queryNorm: String, now: Long) =
        delegate.record(serverId, query, queryNorm, now)

    override suspend fun delete(serverId: String, queryNorm: String) = delegate.delete(serverId, queryNorm)

    override suspend fun clear(serverId: String) = delegate.clear(serverId)

    // Protected primitives are only reached through the delegate's own transactions.
    override suspend fun upsert(line: RecentSearchEntity) = error(UNUSED)

    override suspend fun trim(serverId: String, keep: Int) = error(UNUSED)

    private companion object {
        const val UNUSED = "Internal DAO primitive, not reachable through the holder"
    }
}
