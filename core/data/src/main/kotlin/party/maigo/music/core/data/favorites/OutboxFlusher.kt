package party.maigo.music.core.data.favorites

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.ApplicationScope
import party.maigo.music.core.common.Clock
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.connectivity.ConnectivityMonitor
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.session.SessionEvents
import party.maigo.music.core.database.dao.OutboxDao
import party.maigo.music.core.database.dao.ServerDao
import party.maigo.music.core.database.entity.OutboxEntity
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.network.MusicProvider

/**
 * Sends the pending favorite changes (`outbox`) of the current server, oldest line first.
 *
 * A send is asked after each toggle ([requestFlush]), and, once [start]ed, when the network comes back and when the
 * server answers again ([ServerReachability.unreachable] back to false). Requests are conflated and one loop runs at a
 * time, so a request made during a loop runs one more loop afterwards. Nothing is sent while
 * [ConnectivityMonitor.isOnline] is false.
 *
 * For each line: a success deletes it unless it was rewritten during the call, and reports the server reachable; a
 * network failure stops the loop and keeps every line (the server is marked unreachable); `Forbidden`, `NotFound` or a
 * server error restores the star from before and deletes the line, with no message; rejected credentials go to
 * [SessionEvents.credentialsRejected] and stop the loop. Only counts and error types are logged, never an id or name.
 */
@Singleton
class OutboxFlusher
@Suppress("LongParameterList")
@Inject
constructor(
    @param:ApplicationScope private val scope: CoroutineScope,
    private val outbox: OutboxDao,
    private val serverDao: ServerDao,
    private val servers: ServerRepository,
    private val provider: MusicProvider,
    private val connectivity: ConnectivityMonitor,
    private val reachability: ServerReachability,
    private val session: SessionEvents,
    private val clock: Clock,
    private val dispatchers: DispatcherProvider,
    private val logger: AppLogger
) {
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val workerStarted = AtomicBoolean(false)
    private val started = AtomicBoolean(false)
    private val lock = Mutex()
    private val settledLines = AtomicLong()

    /**
     * Counts the lines this flusher settled (acknowledged, queued back or rolled back) since the app started. A
     * favorites refresh whose fetch overlapped a change of it read the server before or after that line landed, so it
     * must not count as fresh. It moves before each settling write: a refresh that reads it after the write commits
     * always sees the change (at worst one extra fetch).
     */
    fun settled(): Long = settledLines.get()

    /** Starts listening to the network and to the server's reachability, and sends what is already waiting. */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        ensureWorker()
        // State flows: the first value asks for a send of what an earlier run left.
        scope.launch { connectivity.online.collect { online -> if (online) requestFlush() } }
        scope.launch { reachability.unreachable.collect { unreachable -> if (!unreachable) requestFlush() } }
    }

    /** Asks for a send soon. Never waits; works before [start] too. */
    fun requestFlush() {
        ensureWorker()
        requests.trySend(Unit)
    }

    private fun ensureWorker() {
        if (!workerStarted.compareAndSet(false, true)) return
        scope.launch { requests.consumeEach { flush() } }
    }

    /** Sends the lines of the current server once, unless a loop already runs (then waits for it). */
    internal suspend fun flush() {
        withContext(dispatchers.io) {
            lock.withLock {
                try {
                    sendPending()
                } catch (e: CancellationException) {
                    throw e
                } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                    logger.warn(TAG, "Outbox send failed (${e::class.java.simpleName})")
                }
            }
        }
    }

    /** The lines of the current server and its credentials, or null when there is nothing to send now. */
    private class Batch(val lines: List<OutboxEntity>, val credentials: ServerCredentials)

    private suspend fun batch(): Batch? {
        val serverId = serverDao.firstId()?.takeIf { connectivity.isOnline() && !session.isSignedOut(it) }
        val lines = serverId?.let { outbox.pending(it) }.orEmpty()
        if (serverId == null || lines.isEmpty()) return null
        return when (val saved = servers.credentials(serverId)) {
            is AppResult.Success -> Batch(lines, saved.value)
            is AppResult.Failure -> {
                logger.warn(TAG, "Outbox not sent: no credentials (${saved.error.typeName()})")
                null
            }
        }
    }

    private suspend fun sendPending() {
        val batch = batch() ?: return
        var sent = 0
        var refused = 0
        var stop: DomainError? = null
        var serverGone = false
        for (line in batch.lines) {
            when (val outcome = sendIfStillPending(batch.credentials, line)) {
                Outcome.Sent -> sent++
                Outcome.Refused -> refused++
                Outcome.Dropped, Outcome.Skipped -> Unit
                Outcome.ServerGone -> serverGone = true
                // A network failure, rejected credentials or anything unexpected: the rest waits.
                is Outcome.Stopped -> stop = outcome.error
            }
            if (serverGone || stop != null) break
        }
        // Its lines went with the server; another server may be current now and have lines of its own.
        if (serverGone) requestFlush()
        val stopped = stop?.let { ", stopped (${it.typeName()})" }.orEmpty()
        logger.info(TAG, "Outbox: $sent of ${batch.lines.size} sent, $refused refused$stopped")
    }

    private sealed interface Outcome {
        data object Sent : Outcome

        data object Refused : Outcome

        data object Dropped : Outcome

        /** Deleted or rewritten during an earlier call of the loop: a rewrite asked for the next loop. */
        data object Skipped : Outcome

        data class Stopped(val error: DomainError) : Outcome

        /** The server row went away during the loop: its lines went with it, another server may be current now. */
        data object ServerGone : Outcome
    }

    /** Sends [line] unless it changed during an earlier call of the loop; stops once the server row is gone. */
    private suspend fun sendIfStillPending(credentials: ServerCredentials, line: OutboxEntity): Outcome = when {
        !serverDao.exists(line.serverId) -> Outcome.ServerGone
        outbox.line(line.serverId, line.kind, line.remoteId)?.createdAt != line.createdAt -> Outcome.Skipped
        else -> send(credentials, line)
    }

    /** Sends one line and settles it. */
    private suspend fun send(credentials: ServerCredentials, line: OutboxEntity): Outcome {
        val kind = remoteKindOf(line.kind)
        if (kind == null) {
            // No version writes such a line; dropping it keeps it from blocking the queue for good.
            outbox.deleteIfUnchanged(line.serverId, line.kind, line.remoteId, line.createdAt)
            logger.warn(TAG, "Outbox line dropped (unknown kind)")
            return Outcome.Dropped
        }
        val result = if (line.starred) {
            provider.star(credentials, kind, line.remoteId)
        } else {
            provider.unstar(credentials, kind, line.remoteId)
        }
        val error = (result as? AppResult.Failure)?.error
        return when {
            error == null -> {
                settledLines.incrementAndGet()
                outbox.acknowledge(line, clock.nowEpochMillis())
                reachability.reportSuccess()
                Outcome.Sent
            }
            ServerReachability.isNetworkFailure(error) -> {
                // The call may have reached the server: a line toggled back meanwhile must be sent again.
                settledLines.incrementAndGet()
                outbox.requeueIfDropped(line, clock.nowEpochMillis())
                reachability.reportFailure(error)
                Outcome.Stopped(error)
            }
            error == DomainError.Unauthorized -> {
                session.credentialsRejected(line.serverId)
                Outcome.Stopped(error)
            }
            isRefusal(error) -> {
                settledLines.incrementAndGet()
                outbox.rollbackIfUnchanged(line)
                Outcome.Refused
            }
            else -> Outcome.Stopped(error)
        }
    }

    private companion object {
        const val TAG = "OutboxFlusher"
    }
}

/** The server answered and refused this change: the star goes back, the queue goes on. */
private fun isRefusal(error: DomainError) =
    error == DomainError.Forbidden || error == DomainError.NotFound || error is DomainError.ServerError

private fun DomainError.typeName(): String = this::class.java.simpleName
