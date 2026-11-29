package party.maigo.music.core.data.refresh

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.Clock
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.connectivity.ConnectivityMonitor
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.session.SessionEvents
import party.maigo.music.core.database.dao.PageDao
import party.maigo.music.core.database.toStorageError
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.ServerCredentials

/**
 * What the calls of one refresh returned. [result] is the value to write or the error to return (the first one when
 * several calls failed); [networkFailure] is the first failure to get an answer among all the calls, even when
 * [result] holds another error, since it alone tells whether the server answered.
 */
class Fetched<out T>(val result: AppResult<T>, val networkFailure: DomainError?) {
    companion object {
        /** The outcome of a page fetched with one call. */
        fun <T> of(result: AppResult<T>): Fetched<T> =
            Fetched(result, (result as? AppResult.Failure)?.error?.takeIf(ServerReachability::isNetworkFailure))
    }
}

/**
 * The refresh rules every page shares (home, album, artist, playlist, favorites, library lists):
 * - one series of calls at a time per server and page key; a call that waited for the lock checks again: without
 *   `force` it returns when the page is fresh, a forced call returns when a refresh wrote the page while it waited;
 * - an unreachable server is called even with a fresh page, since only an answer clears the banner;
 * - a series that failed to reach the server is shared with the calls that waited for it (asking again would only wait
 *   for another timeout), unless the network went away and came back since it started
 *   ([ConnectivityMonitor.generation]);
 * - offline, [DomainError.NetworkUnavailable] without a call;
 * - [ServerReachability] hears once per series: a failure as soon as one call did not get an answer, a success when
 *   the series succeeded; a cancelled series reports nothing, so it never marks the next server;
 * - rejected credentials go to [SessionEvents.credentialsRejected] and the error is returned (the failure of the
 *   sign-out when it failed); a server already signed out is not called again;
 * - a failed write is a storage error (`toStorageError`), and writes nothing.
 *
 * The keys hold server ids and page ids: never log them.
 */
@Singleton
class PageRefresher
@Suppress("LongParameterList")
@Inject
constructor(
    private val servers: ServerRepository,
    private val pages: PageDao,
    private val connectivity: ConnectivityMonitor,
    private val reachability: ServerReachability,
    private val session: SessionEvents,
    private val clock: Clock,
    private val dispatchers: DispatcherProvider,
    private val logger: AppLogger
) {
    /**
     * The state of one page key. Kept while a call uses it, then dropped: the counters only matter to calls that
     * overlap.
     */
    private class Slot {
        val lock = Mutex()

        /** Calls holding this slot. Guarded by [slots]. */
        var users = 0

        /** Series that wrote the page. Bumped under [lock]; read at entry without it. */
        @Volatile
        var writes = 0

        /** Series that reached the server side, answered or not. Bumped under [lock]; read at entry without it. */
        @Volatile
        var runs = 0

        /** The network failure of the last series, null when it answered. Guarded by [lock]. */
        var lastNetworkFailure: DomainError? = null

        /** The network generation when the series behind [lastNetworkFailure] started. Guarded by [lock]. */
        var failureGeneration = 0L
    }

    private val slots = HashMap<Pair<String, String>, Slot>()

    /**
     * Refreshes the page [key] of [serverId]: [fetch] calls the server with the saved credentials, [write] stores the
     * value with the time of the refresh, in one transaction. Freshness is [isFresh] when given (a page with its own
     * stamps, like the home), else the `page_fetches` stamp of [key], fresh for [maxAgeMillis].
     *
     * The refresher never writes that stamp: without [isFresh], [write] must stamp `page_fetches` for [key] with `now`
     * in the same transaction as the rows (`PageDao.replaceEntries` does), or the page stays stale and every open
     * calls the server.
     */
    @Suppress("LongParameterList") // the page, its freshness and the two steps of a refresh
    suspend fun <T> refresh(
        serverId: String,
        key: String,
        force: Boolean,
        maxAgeMillis: Long = MAX_AGE_MILLIS,
        isFresh: (suspend () -> Boolean)? = null,
        fetch: suspend (ServerCredentials) -> Fetched<T>,
        write: suspend (value: T, now: Long) -> Unit
    ): AppResult<Unit> {
        val id = serverId to key
        val slot = acquire(id)
        try {
            val writesAtEntry = slot.writes
            val runsAtEntry = slot.runs
            val generationAtEntry = connectivity.generation()
            return slot.lock.withLock {
                if (session.isSignedOut(serverId)) return@withLock AppResult.Failure(DomainError.Unauthorized)
                val alreadyRefreshed = if (force) {
                    slot.writes != writesAtEntry
                } else {
                    !reachability.unreachable.value && isFresh(serverId, key, maxAgeMillis, isFresh)
                }
                val sharedFailure = slot.lastNetworkFailure
                    ?.takeIf { slot.runs != runsAtEntry && slot.failureGeneration == generationAtEntry }
                when {
                    sharedFailure != null -> AppResult.Failure(sharedFailure)
                    alreadyRefreshed -> AppResult.Success(Unit)
                    !connectivity.isOnline() -> AppResult.Failure(DomainError.NetworkUnavailable)
                    else -> series(slot, serverId, fetch, write).also {
                        slot.runs++
                        if (it is AppResult.Success) slot.writes++
                    }
                }
            }
        } finally {
            release(id, slot)
        }
    }

    private fun acquire(id: Pair<String, String>): Slot = synchronized(slots) {
        slots.getOrPut(id) { Slot() }.also { it.users++ }
    }

    private fun release(id: Pair<String, String>, slot: Slot) = synchronized(slots) {
        slot.users--
        if (slot.users == 0) slots.remove(id)
    }

    /**
     * A check that fails counts as stale: the refresh then tells whether the storage works. Only the exception type is
     * logged, never the key.
     */
    private suspend fun isFresh(
        serverId: String,
        key: String,
        maxAgeMillis: Long,
        isFresh: (suspend () -> Boolean)?
    ): Boolean = withContext(dispatchers.io) {
        try {
            isFresh?.invoke()
                ?: pages.fetch(serverId, key)?.let { clock.nowEpochMillis() - it.fetchedAt <= maxAgeMillis }
                ?: false
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            logger.warn(TAG, "Freshness check failed (${e::class.java.simpleName})")
            false
        }
    }

    private suspend fun <T> series(
        slot: Slot,
        serverId: String,
        fetch: suspend (ServerCredentials) -> Fetched<T>,
        write: suspend (T, Long) -> Unit
    ): AppResult<Unit> = withContext(dispatchers.io) {
        slot.lastNetworkFailure = null
        slot.failureGeneration = connectivity.generation()
        when (val credentials = servers.credentials(serverId)) {
            is AppResult.Failure -> credentials
            is AppResult.Success -> {
                val fetched = fetch(credentials.value)
                // A refresh cancelled by a sign-out or a server switch must not mark the next server.
                ensureActive()
                slot.lastNetworkFailure = fetched.networkFailure
                fetched.networkFailure?.let(reachability::reportFailure)
                when (val result = fetched.result) {
                    is AppResult.Failure ->
                        if (result.error == DomainError.Unauthorized) rejected(serverId) else result
                    is AppResult.Success -> {
                        if (fetched.networkFailure == null) reachability.reportSuccess()
                        store(result.value, write)
                    }
                }
            }
        }
    }

    private suspend fun rejected(serverId: String): AppResult<Unit> =
        when (val signOut = session.credentialsRejected(serverId)) {
            is AppResult.Success -> AppResult.Failure(DomainError.Unauthorized)
            is AppResult.Failure -> signOut
        }

    private suspend fun <T> store(value: T, write: suspend (T, Long) -> Unit): AppResult<Unit> = try {
        write(value, clock.nowEpochMillis())
        AppResult.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        AppResult.Failure(e.toStorageError())
    }

    companion object {
        /** A page is fresh for 15 minutes after its fetch. */
        const val MAX_AGE_MILLIS = 15 * 60_000L

        private const val TAG = "PageRefresher"
    }
}
