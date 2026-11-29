package party.maigo.music.core.data.refresh

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.connectivity.ConnectivityState
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.model.DomainError

/**
 * What a screen needs to know about the refreshes of its page. [active] counts the refreshes in flight (silent,
 * pulled or retried); [pulls] counts those started by a pull, so the indicator stays until the last one ends.
 * [failure] is the error of the last refresh, null when it succeeded; [failedOnline] tells that it failed while the
 * connection was [ConnectivityState.Online], the only case the error notification may show; [dismissed] tells that
 * the notification of that failure was closed.
 */
data class RefreshSession(
    val active: Int = 0,
    val pulls: Int = 0,
    val failure: DomainError? = null,
    val failedOnline: Boolean = false,
    val dismissed: Boolean = false
) {
    /** The pull-to-refresh indicator: only a pull sets it. */
    val isRefreshing: Boolean get() = pulls > 0

    /**
     * The empty state of a page with nothing cached: null (loading) while a refresh runs or before one failed, else
     * the kind of the last failure ([RefreshFailureKind.of]).
     */
    fun emptyState(connection: ConnectivityState): RefreshFailureKind? = when {
        active > 0 -> null
        else -> failure?.let { RefreshFailureKind.of(it, connection) }
    }

    /**
     * The error notification over cached content: the last refresh failed while online, its notification was not
     * closed, the connection is online now and the content is shown.
     */
    fun showsError(contentShown: Boolean, connection: ConnectivityState): Boolean =
        contentShown && failedOnline && !dismissed && connection == ConnectivityState.Online

    internal fun started(pulled: Boolean) = copy(active = active + 1, pulls = if (pulled) pulls + 1 else pulls)

    internal fun finished(outcome: Outcome, pulled: Boolean, online: Boolean): RefreshSession {
        val ended = copy(active = active - 1, pulls = if (pulled) pulls - 1 else pulls)
        return when (outcome) {
            Outcome.Succeeded -> ended.copy(failure = null, failedOnline = false, dismissed = false)
            is Outcome.Failed -> ended.copy(failure = outcome.error, failedOnline = online, dismissed = false)
            Outcome.Cancelled -> ended
        }
    }

    /** How a refresh ended. */
    internal sealed interface Outcome {
        data object Succeeded : Outcome

        data class Failed(val error: DomainError) : Outcome

        data object Cancelled : Outcome
    }
}

/**
 * The refresh triggers every page shares (home, album, artist, playlist, tabs): a silent refresh each time the
 * screen starts ([opened], free when the cache is fresh), when the network comes back, and a forced one on a pull
 * ([pull], with the indicator) or a retry ([retry], silent). The state of those refreshes is [session].
 *
 * [serve] runs while a server is the current one, in the caller's scope (usually `viewModelScope`): the refreshes
 * run in it, continue silently while the screen is in the background, and stop with the server. Before the first
 * start no refresh runs; [serve] makes up for a start that came first, so a start gives exactly one refresh.
 * Rejected credentials are not a failure: the shared refresher already signed the server out and the navigation
 * leaves the page, so the page keeps what it shows. Call it from the main thread.
 */
class PageRefreshRunner(
    private val connectivity: ConnectivityStatus,
    private val refresh: suspend (serverId: String, force: Boolean) -> AppResult<Unit>
) {
    private val state = MutableStateFlow(RefreshSession())
    val session: StateFlow<RefreshSession> = state.asStateFlow()

    /** True once the screen has started at least once: refreshes on open wait for it. */
    private var opened = false

    /** The server being served and the scope of its work: pulls and retries run in it and end with the server. */
    private var serving: Serving? = null

    private class Serving(val id: String, val scope: CoroutineScope)

    /** The screen starts, first time or back from the background. */
    fun opened() {
        opened = true
        serving?.let { it.scope.launch { run(it.id, force = false, pulled = false) } }
    }

    /** Pull to refresh: always asks the server and shows the indicator. */
    fun pull() = launchForced(pulled = true)

    /** « Réessayer » on the notification or an empty state: always asks the server, silently. */
    fun retry() = launchForced(pulled = false)

    /** The cross of the error notification, or its own closing. */
    fun dismissError() = state.update { it.copy(dismissed = true) }

    /** Forgets the refreshes of the previous server. */
    fun reset() {
        state.value = RefreshSession()
    }

    /** Runs while [serverId] is the current server: refreshes once the screen started and on each network return. */
    suspend fun serve(serverId: String): Unit = coroutineScope {
        serving = Serving(serverId, this)
        try {
            if (opened) launch { run(serverId, force = false, pulled = false) }
            var wasOnline = connectivity.online.value
            connectivity.online.collect { now ->
                if (!wasOnline && now) launch { run(serverId, force = false, pulled = false) }
                wasOnline = now
            }
        } finally {
            serving = null
        }
    }

    private fun launchForced(pulled: Boolean) {
        val current = serving ?: return
        current.scope.launch { run(current.id, force = true, pulled = pulled) }
    }

    private suspend fun run(serverId: String, force: Boolean, pulled: Boolean) {
        state.update { it.started(pulled) }
        var outcome: RefreshSession.Outcome = RefreshSession.Outcome.Cancelled
        try {
            outcome = when (val result = refresh(serverId, force)) {
                is AppResult.Success -> RefreshSession.Outcome.Succeeded
                is AppResult.Failure ->
                    if (result.error == DomainError.Unauthorized) {
                        RefreshSession.Outcome.Cancelled
                    } else {
                        RefreshSession.Outcome.Failed(result.error)
                    }
            }
        } finally {
            val online = connectivity.current() == ConnectivityState.Online
            state.update { it.finished(outcome, pulled, online) }
        }
    }
}
