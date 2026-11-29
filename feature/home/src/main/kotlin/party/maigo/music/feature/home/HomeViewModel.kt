package party.maigo.music.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.Clock
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.connectivity.ConnectivityState
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.data.home.HomeRepository
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.model.DomainError

private const val STOP_TIMEOUT_MILLIS = 5_000L
private const val MORNING_START_HOUR = 5
private const val EVENING_START_HOUR = 18

/** The errors that mean « no connection » or « server unreachable »: nothing else may claim either. */
private val NETWORK_ERRORS =
    setOf<DomainError?>(DomainError.NetworkUnavailable, DomainError.Unreachable, DomainError.Timeout)

/** How a refresh ended. */
private sealed interface Outcome {
    data object Succeeded : Outcome

    data class Failed(val error: DomainError) : Outcome

    data object Cancelled : Outcome
}

/**
 * What the screen needs to know about the refreshes. [active] counts the refreshes in flight (silent, pulled or
 * retried); [pulls] counts those started by a pull, so the indicator stays until the last one ends. [failure] is the
 * error of the last refresh, null when it succeeded; [failedOnline] tells that it failed while the banner was
 * online, which is the only case the error line may show.
 */
private data class Session(
    val active: Int = 0,
    val pulls: Int = 0,
    val failure: DomainError? = null,
    val failedOnline: Boolean = false,
    val dismissed: Boolean = false
) {
    fun started(pulled: Boolean) = copy(active = active + 1, pulls = if (pulled) pulls + 1 else pulls)

    fun finished(outcome: Outcome, pulled: Boolean, online: Boolean): Session {
        val ended = copy(active = active - 1, pulls = if (pulled) pulls - 1 else pulls)
        return when (outcome) {
            Outcome.Succeeded -> ended.copy(failure = null, failedOnline = false, dismissed = false)
            is Outcome.Failed -> ended.copy(failure = outcome.error, failedOnline = online, dismissed = false)
            Outcome.Cancelled -> ended
        }
    }
}

/** The server being served and the scope of the work done for it. */
private class Serving(val id: String, val scope: CoroutineScope)

/** The cached home once mapped, with what decides between its states. */
private class Cached(val isEmptyCache: Boolean, val loaded: HomeUiContent.Loaded)

/**
 * The home screen state: the cached home of the current server, refreshed each time the screen starts, by pull, by
 * retry and when the connection comes back. The name of the account and the names of the music are never logged.
 *
 * The refreshes, including the one on reconnection, run in the scope of the current server inside `viewModelScope`:
 * they continue silently while the screen is in the background, and stop with the server or the view model. The
 * greeting is only computed while the state is collected. A manual change of the clock or of the time zone is picked
 * up at the next 5:00 or 18:00 boundary or when the state is collected again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val servers: ServerRepository,
    private val home: HomeRepository,
    private val connectivity: ConnectivityStatus,
    private val clock: Clock,
    private val dispatchers: DispatcherProvider
) : ViewModel() {
    private val serverId = MutableStateFlow<String?>(null)
    private val username = MutableStateFlow("")
    private val session = MutableStateFlow(Session())

    private val eventChannel = Channel<HomeEvent>(Channel.BUFFERED)

    /** One-shot events, each delivered once, even if it was sent while nobody collected. */
    val events: Flow<HomeEvent> = eventChannel.receiveAsFlow()

    /** The server being signed out (or already signed out): a second rejection must not repeat it. */
    @Volatile
    private var signingOut: String? = null

    /** True once the screen has started at least once: refreshes on open wait for it. */
    private var opened = false

    /** The server being served and the scope of its work: pulls and retries run in it and end with the server. */
    private var serving: Serving? = null

    /** Emits now, then again at each 5:00 and 18:00 of the clock zone, waiting for the computed delay. */
    private val greeting: Flow<HomeGreeting> = flow {
        while (true) {
            emit(greetingNow())
            delay(millisToNextBoundary())
        }
    }.distinctUntilChanged()

    private val cached: Flow<Cached?> = serverId.flatMapLatest { id ->
        flow {
            emit(null)
            if (id != null) {
                emitAll(home.observeHome(id).map { Cached(it.isEmptyCache, it.toLoaded()) })
            }
        }
    }.flowOn(dispatchers.default)

    val uiState: StateFlow<HomeUiState> = combine(
        greeting,
        username,
        cached,
        session,
        connectivity.state
    ) { greeting, name, cached, session, connection ->
        val content = contentOf(cached, session, connection)
        HomeUiState(
            greeting = greeting,
            username = name,
            content = content,
            isRefreshing = session.pulls > 0,
            showRefreshError = content is HomeUiContent.Loaded &&
                session.failedOnline &&
                !session.dismissed &&
                connection == ConnectivityState.Online
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        HomeUiState(greetingNow(), "", HomeUiContent.Loading, isRefreshing = false, showRefreshError = false)
    )

    init {
        viewModelScope.launch {
            servers.observeCurrentServer()
                .map { (it as? ServerState.Present)?.server?.id }
                .distinctUntilChanged()
                .collect { id -> serverId.value = id }
        }
        viewModelScope.launch {
            serverId.collectLatest { id ->
                username.value = ""
                session.value = Session()
                if (id != null) serve(id)
            }
        }
    }

    fun onAction(action: HomeAction) {
        when (action) {
            HomeAction.Opened -> onOpened()
            HomeAction.Refresh -> launchRefresh(pulled = true)
            HomeAction.Retry -> launchRefresh(pulled = false)
            HomeAction.DismissError -> session.update { it.copy(dismissed = true) }
        }
    }

    /**
     * Each start of the screen asks for a silent refresh (free when the cache is fresh). Before the first start no
     * refresh runs; [serve] makes up for it, so a start gives exactly one refresh.
     */
    private fun onOpened() {
        opened = true
        serving?.let { it.scope.launch { refresh(it.id, force = false, pulled = false) } }
    }

    /**
     * Runs while [id] is the current server: loads the account name, refreshes once the screen is opened and on
     * reconnection.
     */
    private suspend fun serve(id: String): Unit = coroutineScope {
        serving = Serving(id, this)
        try {
            launch { username.value = loadUsername(id) }
            if (opened) launch { refresh(id, force = false, pulled = false) }
            var wasOnline = connectivity.online.value
            connectivity.online.collect { now ->
                if (!wasOnline && now) launch { refresh(id, force = false, pulled = false) }
                wasOnline = now
            }
        } finally {
            serving = null
        }
    }

    private suspend fun loadUsername(id: String): String = withContext(dispatchers.io) {
        (servers.credentials(id) as? AppResult.Success)?.value?.username.orEmpty()
    }

    private fun launchRefresh(pulled: Boolean) {
        val current = serving ?: return
        current.scope.launch { refresh(current.id, force = true, pulled = pulled) }
    }

    private suspend fun refresh(id: String, force: Boolean, pulled: Boolean) {
        session.update { it.started(pulled) }
        var outcome: Outcome = Outcome.Cancelled
        try {
            outcome = when (val result = home.refresh(id, force)) {
                is AppResult.Success -> Outcome.Succeeded
                is AppResult.Failure ->
                    // Signed out: the server is gone and the screen is leaving, so nothing is shown as failed.
                    if (result.error == DomainError.Unauthorized && signOut(id)) {
                        Outcome.Cancelled
                    } else {
                        Outcome.Failed(result.error)
                    }
            }
        } finally {
            val online = connectivity.current() == ConnectivityState.Online
            session.update { it.finished(outcome, pulled, online) }
        }
    }

    /**
     * Forgets the server whose credentials were rejected, then tells the route. The address and the username are read
     * first, since signing out erases the credentials. Not cancellable: the server row disappearing ends the work of
     * the server, and the event must still be sent. False when the sign-out failed, so the failure shows as usual.
     */
    private suspend fun signOut(id: String): Boolean {
        if (signingOut == id) return true
        signingOut = id
        return withContext(NonCancellable) {
            val credentials = withContext(dispatchers.io) { (servers.credentials(id) as? AppResult.Success)?.value }
            when (servers.signOut(id)) {
                is AppResult.Success -> {
                    eventChannel.trySend(
                        HomeEvent.SignedOut(credentials?.baseUrl.orEmpty(), credentials?.username.orEmpty())
                    )
                    true
                }
                is AppResult.Failure -> {
                    signingOut = null
                    false
                }
            }
        }
    }

    private fun contentOf(cached: Cached?, session: Session, connection: ConnectivityState): HomeUiContent = when {
        cached == null -> HomeUiContent.Loading
        !cached.isEmptyCache -> if (cached.loaded.isEmpty()) HomeUiContent.EmptyLibrary else cached.loaded
        session.active > 0 -> HomeUiContent.Loading
        // No connection wins: NetworkUnavailable and a lost network show it, any other network error means the
        // server did not answer.
        session.failure in NETWORK_ERRORS ->
            if (session.failure == DomainError.NetworkUnavailable || connection == ConnectivityState.NoConnection) {
                HomeUiContent.NoConnectionEmpty
            } else {
                HomeUiContent.ServerUnreachableEmpty
            }
        session.failure != null -> HomeUiContent.LoadFailed
        else -> HomeUiContent.Loading
    }

    private fun greetingNow(): HomeGreeting {
        val hour = Instant.ofEpochMilli(clock.nowEpochMillis()).atZone(clock.zone()).hour
        return if (hour in MORNING_START_HOUR until EVENING_START_HOUR) HomeGreeting.Morning else HomeGreeting.Evening
    }

    /** Time until the next 5:00 or 18:00 in the clock zone, at least 1 ms. */
    private fun millisToNextBoundary(): Long {
        val zone = clock.zone()
        val now = Instant.ofEpochMilli(clock.nowEpochMillis()).atZone(zone)
        val today = now.toLocalDate()
        val next = listOf(
            today.atTime(MORNING_START_HOUR, 0),
            today.atTime(EVENING_START_HOUR, 0),
            today.plusDays(1).atTime(MORNING_START_HOUR, 0)
        ).map { it.atZone(zone) }.first { it.isAfter(now) }
        return Duration.between(now, next).toMillis().coerceAtLeast(1L)
    }
}
