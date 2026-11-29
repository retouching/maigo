package party.maigo.music.core.database.dao

import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.entity.OutboxEntity
import party.maigo.music.core.database.entity.OutboxKey
import party.maigo.music.core.database.observe

/** [OutboxDao] bound to whatever database [holder] currently holds. Flows restart on its generation. */
@Suppress("TooManyFunctions") // mirrors every OutboxDao method
class HolderOutboxDao(private val holder: MaigoDatabaseHolder) : OutboxDao() {
    private val delegate: OutboxDao get() = holder.database.outboxDao()

    override suspend fun enqueue(
        serverId: String,
        kind: String,
        id: String,
        starred: Boolean,
        currentStarredAt: Long?,
        now: Long
    ): Long? = delegate.enqueue(serverId, kind, id, starred, currentStarredAt, now)

    override suspend fun starOptimistically(serverId: String, kind: String, id: String, starred: Boolean, now: Long) =
        delegate.starOptimistically(serverId, kind, id, starred, now)

    override suspend fun toggle(serverId: String, kind: String, id: String, now: Long): Boolean =
        delegate.toggle(serverId, kind, id, now)

    override suspend fun acknowledge(sent: OutboxEntity, now: Long) = delegate.acknowledge(sent, now)

    override suspend fun requeueIfDropped(sent: OutboxEntity, now: Long) = delegate.requeueIfDropped(sent, now)

    override suspend fun rollbackIfUnchanged(sent: OutboxEntity): Boolean = delegate.rollbackIfUnchanged(sent)

    override suspend fun setStarred(serverId: String, kind: String, id: String, starredAt: Long?) =
        delegate.setStarred(serverId, kind, id, starredAt)

    override suspend fun line(serverId: String, kind: String, id: String): OutboxEntity? =
        delegate.line(serverId, kind, id)

    override suspend fun pending(serverId: String): List<OutboxEntity> = delegate.pending(serverId)

    override fun observePendingIds(serverId: String): Flow<Set<OutboxKey>> =
        holder.observe { it.outboxDao().observePendingIds(serverId) }

    override suspend fun deleteIfUnchanged(serverId: String, kind: String, id: String, createdAt: Long): Int =
        delegate.deleteIfUnchanged(serverId, kind, id, createdAt)

    override fun count(serverId: String): Flow<Int> = holder.observe { it.outboxDao().count(serverId) }

    // Protected primitives are only reached through the delegate's own transactions.
    override suspend fun setPreviousStarredAt(serverId: String, kind: String, id: String, previousStarredAt: Long?) =
        error(UNUSED)

    override suspend fun serverExists(serverId: String): Boolean = error(UNUSED)

    override fun observePendingKeys(serverId: String): Flow<List<OutboxKey>> = error(UNUSED)

    override suspend fun find(serverId: String, kind: String, id: String): OutboxEntity? = error(UNUSED)

    override suspend fun upsert(line: OutboxEntity) = error(UNUSED)

    override suspend fun delete(serverId: String, kind: String, id: String) = error(UNUSED)

    override suspend fun trackStarredAt(serverId: String, id: String): Long? = error(UNUSED)

    override suspend fun albumStarredAt(serverId: String, id: String): Long? = error(UNUSED)

    override suspend fun artistStarredAt(serverId: String, id: String): Long? = error(UNUSED)

    override suspend fun setTrackStarred(serverId: String, id: String, starredAt: Long?) = error(UNUSED)

    override suspend fun setAlbumStarred(serverId: String, id: String, starredAt: Long?) = error(UNUSED)

    override suspend fun setArtistStarred(serverId: String, id: String, starredAt: Long?) = error(UNUSED)

    private companion object {
        const val UNUSED = "Internal DAO primitive, not reachable through the holder"
    }
}
