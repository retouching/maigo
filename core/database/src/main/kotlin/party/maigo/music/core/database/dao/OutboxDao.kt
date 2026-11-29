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
     * one and moves `created_at` to [now]. Any `created_at` is at least one millisecond after the last one this DAO
     * wrote for the server, deleted lines included, so a sender can tell the line changed. When the wanted state is
     * the state from before, the line is deleted and that state is returned.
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
        val createdAt = nextCreatedAt(serverId, now, after = line?.createdAt)
        upsert(OutboxEntity(serverId, kind, id, starred, previous, createdAt))
        return if (starred) createdAt else null
    }

    /** Stars or unstars the catalog row right away and queues the change, in one transaction. */
    @Transaction
    open suspend fun starOptimistically(serverId: String, kind: String, id: String, starred: Boolean, now: Long) {
        val current = starredAt(serverId, kind, id)
        setStarred(serverId, kind, id, enqueue(serverId, kind, id, starred, current, now))
    }

    private suspend fun starredAt(serverId: String, kind: String, id: String): Long? = when (kind) {
        StarKind.TRACK -> trackStarredAt(serverId, id)
        StarKind.ALBUM -> albumStarredAt(serverId, id)
        StarKind.ARTIST -> artistStarredAt(serverId, id)
        else -> unknownKind()
    }

    /**
     * Flips the item's star: the wanted state of its pending line when it has one, else its row's star. Shows the
     * new state on the row and queues it ([starOptimistically]) in one transaction, and returns it.
     */
    @Transaction
    open suspend fun toggle(serverId: String, kind: String, id: String, now: Long): Boolean {
        val starred = !(find(serverId, kind, id)?.starred ?: (starredAt(serverId, kind, id) != null))
        starOptimistically(serverId, kind, id, starred, now)
        return starred
    }

    /**
     * The server took [sent]. Deletes its line when it did not change during the call; keeps a line rewritten
     * meanwhile (it is sent again), with the sent state as the one to restore on a refusal. A line deleted meanwhile
     * (a toggle back to the state from before) is queued
     * again ([requeueIfDropped]), since the server now holds the state that was sent.
     */
    @Transaction
    open suspend fun acknowledge(sent: OutboxEntity, now: Long) {
        if (deleteIfUnchanged(sent.serverId, sent.kind, sent.remoteId, sent.createdAt) == 1) return
        if (find(sent.serverId, sent.kind, sent.remoteId) == null) {
            requeueIfDropped(sent, now)
        } else {
            // The server now holds the sent state: a refusal of the resend must restore that one.
            setPreviousStarredAt(sent.serverId, sent.kind, sent.remoteId, if (sent.starred) sent.createdAt else null)
        }
    }

    /**
     * The server may hold [sent] (sent, or a call whose answer never came). When its line was deleted during the
     * call (toggled back to the state from before), queues that state again, with the sent state as the one to
     * restore on a refusal, and shows it on the row. A line still there, or a server gone, changes nothing.
     */
    @Transaction
    open suspend fun requeueIfDropped(sent: OutboxEntity, now: Long) {
        if (find(sent.serverId, sent.kind, sent.remoteId) != null || !serverExists(sent.serverId)) return
        val wanted = !sent.starred
        val createdAt = nextCreatedAt(sent.serverId, now, after = sent.createdAt)
        val sentStarredAt = if (sent.starred) sent.createdAt else null
        upsert(OutboxEntity(sent.serverId, sent.kind, sent.remoteId, wanted, sentStarredAt, createdAt))
        // The row shows the state from before the sent line: its exact star when it had one.
        setStarred(sent.serverId, sent.kind, sent.remoteId, if (wanted) sent.previousStarredAt ?: createdAt else null)
    }

    /**
     * The server refused [sent]. When its line did not change during the call, restores the row's star from before
     * and deletes the line, and returns true. A line rewritten or deleted meanwhile is left alone (false).
     */
    @Transaction
    open suspend fun rollbackIfUnchanged(sent: OutboxEntity): Boolean {
        val line = find(sent.serverId, sent.kind, sent.remoteId)
        if (line == null || line.createdAt != sent.createdAt) return false
        setStarred(sent.serverId, sent.kind, sent.remoteId, line.previousStarredAt)
        delete(sent.serverId, sent.kind, sent.remoteId)
        return true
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

    /** The pending line of one item, null without one. */
    open suspend fun line(serverId: String, kind: String, id: String): OutboxEntity? = find(serverId, kind, id)

    /** Deletes the line only if it still has the [createdAt] that was sent; returns the number of lines deleted. */
    @Query(
        "DELETE FROM outbox WHERE server_id = :serverId AND kind = :kind AND remote_id = :id " +
            "AND created_at = :createdAt"
    )
    abstract suspend fun deleteIfUnchanged(serverId: String, kind: String, id: String, createdAt: Long): Int

    @Query("SELECT COUNT(*) FROM outbox WHERE server_id = :serverId")
    abstract fun count(serverId: String): Flow<Int>

    @Query(
        "UPDATE outbox SET previous_starred_at = :previousStarredAt " +
            "WHERE server_id = :serverId AND kind = :kind AND remote_id = :id"
    )
    protected abstract suspend fun setPreviousStarredAt(
        serverId: String,
        kind: String,
        id: String,
        previousStarredAt: Long?
    )

    @Query("SELECT EXISTS(SELECT 1 FROM servers WHERE id = :serverId)")
    protected abstract suspend fun serverExists(serverId: String): Boolean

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

    /**
     * The last `created_at` written per server by this instance: a new line never reuses one, even when the clock
     * goes back or a line was deleted in the same millisecond, so a sender can tell any rewrite from its line.
     */
    private val lastCreatedAt = HashMap<String, Long>()

    /** Reads and moves the floor in one step, so two writes on one server never get the same value. */
    private fun nextCreatedAt(serverId: String, now: Long, after: Long?): Long = synchronized(lastCreatedAt) {
        var next = now
        lastCreatedAt[serverId]?.let { next = maxOf(next, it + 1) }
        after?.let { next = maxOf(next, it + 1) }
        lastCreatedAt[serverId] = next
        next
    }

    private fun requireKind(kind: String) {
        if (kind != StarKind.TRACK && kind != StarKind.ALBUM && kind != StarKind.ARTIST) unknownKind()
    }

    private fun unknownKind(): Nothing = throw IllegalArgumentException("Unknown star kind")
}
