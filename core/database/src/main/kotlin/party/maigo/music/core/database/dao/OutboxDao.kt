package party.maigo.music.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import party.maigo.music.core.database.entity.OutboxEntity
import party.maigo.music.core.database.entity.OutboxKey
import party.maigo.music.core.database.entity.StarKind

/**
 * The favorite changes waiting for the server (`outbox`), one line per item, and the optimistic `starred_at` writes
 * on the catalog rows. `kind` is a [StarKind] value; any other value is refused with [IllegalArgumentException].
 */
@Suppress("TooManyFunctions") // one Room DAO, with one statement per catalog table
@Dao
abstract class OutboxDao {
    /**
     * Records that [serverId]'s item should be [starred], and returns the `starred_at` its catalog row should show.
     *
     * A first line keeps [currentStarredAt] as the state from before. A later call keeps that state, sets the wanted
     * one and moves `created_at` to [now] (at least one millisecond after the last value, so a sender can tell the line
     * changed). When the wanted state is the state from before, the line is deleted and that state is returned.
     */
    @Suppress("LongParameterList") // the item, its wanted and current states, and the time
    @Transaction
    open suspend fun enqueue(
        serverId: String,
        kind: String,
        id: String,
        starred: Boolean,
        currentStarredAt: Long?,
        now: Long
    ): Long? {
        requireKind(kind)
        val line = find(serverId, kind, id)
        val previous = if (line == null) currentStarredAt else line.previousStarredAt
        if (starred == (previous != null)) {
            delete(serverId, kind, id)
            return previous
        }
        val createdAt = if (line == null) now else maxOf(now, line.createdAt + 1)
        upsert(OutboxEntity(serverId, kind, id, starred, previous, createdAt))
        return if (starred) createdAt else null
    }

    /** Stars or unstars the catalog row right away and queues the change, in one transaction. */
    @Transaction
    open suspend fun starOptimistically(serverId: String, kind: String, id: String, starred: Boolean, now: Long) {
        val current = when (kind) {
            StarKind.TRACK -> trackStarredAt(serverId, id)
            StarKind.ALBUM -> albumStarredAt(serverId, id)
            StarKind.ARTIST -> artistStarredAt(serverId, id)
            else -> unknownKind()
        }
        setStarred(serverId, kind, id, enqueue(serverId, kind, id, starred, current, now))
    }

    /** Sets `starred_at` on one catalog row of [serverId]. A missing row changes nothing. */
    open suspend fun setStarred(serverId: String, kind: String, id: String, starredAt: Long?) {
        when (kind) {
            StarKind.TRACK -> setTrackStarred(serverId, id, starredAt)
            StarKind.ALBUM -> setAlbumStarred(serverId, id, starredAt)
            StarKind.ARTIST -> setArtistStarred(serverId, id, starredAt)
            else -> unknownKind()
        }
    }

    /** The lines of [serverId] in the order they were last written. */
    @Query("SELECT * FROM outbox WHERE server_id = :serverId ORDER BY created_at, kind, remote_id")
    abstract suspend fun pending(serverId: String): List<OutboxEntity>

    /** The items of [serverId] with a pending change. */
    open fun observePendingIds(serverId: String): Flow<Set<OutboxKey>> = observePendingKeys(serverId).map { it.toSet() }

    /** Deletes the line only if it still has the [createdAt] that was sent; returns the number of lines deleted. */
    @Query(
        "DELETE FROM outbox WHERE server_id = :serverId AND kind = :kind AND remote_id = :id " +
            "AND created_at = :createdAt"
    )
    abstract suspend fun deleteIfUnchanged(serverId: String, kind: String, id: String, createdAt: Long): Int

    @Query("SELECT COUNT(*) FROM outbox WHERE server_id = :serverId")
    abstract fun count(serverId: String): Flow<Int>

    @Query("SELECT kind, remote_id FROM outbox WHERE server_id = :serverId")
    protected abstract fun observePendingKeys(serverId: String): Flow<List<OutboxKey>>

    @Query("SELECT * FROM outbox WHERE server_id = :serverId AND kind = :kind AND remote_id = :id")
    protected abstract suspend fun find(serverId: String, kind: String, id: String): OutboxEntity?

    @Upsert
    protected abstract suspend fun upsert(line: OutboxEntity)

    @Query("DELETE FROM outbox WHERE server_id = :serverId AND kind = :kind AND remote_id = :id")
    protected abstract suspend fun delete(serverId: String, kind: String, id: String)

    @Query("SELECT starred_at FROM tracks WHERE server_id = :serverId AND id = :id")
    protected abstract suspend fun trackStarredAt(serverId: String, id: String): Long?

    @Query("SELECT starred_at FROM albums WHERE server_id = :serverId AND id = :id")
    protected abstract suspend fun albumStarredAt(serverId: String, id: String): Long?

    @Query("SELECT starred_at FROM artists WHERE server_id = :serverId AND id = :id")
    protected abstract suspend fun artistStarredAt(serverId: String, id: String): Long?

    @Query("UPDATE tracks SET starred_at = :starredAt WHERE server_id = :serverId AND id = :id")
    protected abstract suspend fun setTrackStarred(serverId: String, id: String, starredAt: Long?)

    @Query("UPDATE albums SET starred_at = :starredAt WHERE server_id = :serverId AND id = :id")
    protected abstract suspend fun setAlbumStarred(serverId: String, id: String, starredAt: Long?)

    @Query("UPDATE artists SET starred_at = :starredAt WHERE server_id = :serverId AND id = :id")
    protected abstract suspend fun setArtistStarred(serverId: String, id: String, starredAt: Long?)

    private fun requireKind(kind: String) {
        if (kind != StarKind.TRACK && kind != StarKind.ALBUM && kind != StarKind.ARTIST) unknownKind()
    }

    private fun unknownKind(): Nothing = throw IllegalArgumentException("Unknown star kind")
}
