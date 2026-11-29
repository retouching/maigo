package party.maigo.music.core.data.fakes

import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.database.dao.OutboxDao
import party.maigo.music.core.database.entity.OutboxEntity
import party.maigo.music.core.database.entity.OutboxKey

/**
 * [OutboxDao] over [real] that records, on each settling write (`acknowledge`, `requeueIfDropped`,
 * `rollbackIfUnchanged`), the write's name and the value [readCounter] gives at the moment of the call.
 */
@Suppress("TooManyFunctions") // mirrors every OutboxDao method
class SettleRecordingOutboxDao(private val real: OutboxDao) : OutboxDao() {
    var readCounter: () -> Long = { 0L }

    val settleCalls = mutableListOf<Pair<String, Long>>()

    override suspend fun enqueue(
        serverId: String,
        kind: String,
        id: String,
        starred: Boolean,
        currentStarredAt: Long?,
        now: Long
    ): Long? = real.enqueue(serverId, kind, id, starred, currentStarredAt, now)

    override suspend fun starOptimistically(serverId: String, kind: String, id: String, starred: Boolean, now: Long) =
        real.starOptimistically(serverId, kind, id, starred, now)

    override suspend fun toggle(serverId: String, kind: String, id: String, now: Long): Boolean =
        real.toggle(serverId, kind, id, now)

    override suspend fun acknowledge(sent: OutboxEntity, now: Long) {
        settleCalls += "acknowledge" to readCounter()
        real.acknowledge(sent, now)
    }

    override suspend fun requeueIfDropped(sent: OutboxEntity, now: Long) {
        settleCalls += "requeueIfDropped" to readCounter()
        real.requeueIfDropped(sent, now)
    }

    override suspend fun rollbackIfUnchanged(sent: OutboxEntity): Boolean {
        settleCalls += "rollbackIfUnchanged" to readCounter()
        return real.rollbackIfUnchanged(sent)
    }

    override suspend fun setStarred(serverId: String, kind: String, id: String, starredAt: Long?) =
        real.setStarred(serverId, kind, id, starredAt)

    override suspend fun line(serverId: String, kind: String, id: String): OutboxEntity? = real.line(serverId, kind, id)

    override suspend fun pending(serverId: String): List<OutboxEntity> = real.pending(serverId)

    override fun observePendingIds(serverId: String): Flow<Set<OutboxKey>> = real.observePendingIds(serverId)

    override suspend fun deleteIfUnchanged(serverId: String, kind: String, id: String, createdAt: Long): Int =
        real.deleteIfUnchanged(serverId, kind, id, createdAt)

    override fun count(serverId: String): Flow<Int> = real.count(serverId)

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
        const val UNUSED = "Internal DAO primitive, reached through the real DAO only"
    }
}
