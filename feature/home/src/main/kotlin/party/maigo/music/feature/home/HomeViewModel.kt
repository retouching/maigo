package party.maigo.music.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.Clock
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.actions.ItemActions
import party.maigo.music.core.data.connectivity.ConnectivityState
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.data.home.HomeRepository
import party.maigo.music.core.data.refresh.PageRefreshRunner
import party.maigo.music.core.data.refresh.RefreshFailureKind
import party.maigo.music.core.data.refresh.RefreshSession
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.model.library.MenuTarget

private val ONLY_ALL = persistentListOf(HomeFilter.All)
private const val STOP_TIMEOUT_MILLIS = 5_000L
private const val MORNING_START_HOUR = 5
private const val AFTERNOON_START_HOUR = 12
private const val EVENING_START_HOUR = 18

/**
 * The cached home once mapped, with what decides between its states. [loaded] is already filtered by the chip;
 * [libraryEmpty] looks at the whole library, so an empty chip is never taken for an empty library.
 */
private class Cached(
    val isEmptyCache: Boolean,
    val libraryEmpty: Boolean,
    val loaded: HomeUiContent.Loaded,
    val filters: ImmutableList<HomeFilter>
)

/**
 * The home screen state: the cached home of the current server, refreshed each time the screen starts, by pull, by
 * retry and when the connection comes back. The name of the account and the names of the music are never logged.
 *
 * The refreshes, including the one on reconnection, run in the scope of the current server inside `viewModelScope`:
 * they continue silently while the screen is in the background, and stop with the server or the view model. The
 * greeting is only computed while the state is collected. A manual change of the clock or of the time zone is picked
 * up at the next 5:00, 12:00 or 18:00 boundary or when the state is collected again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val servers: ServerRepository,
    private val home: HomeRepository,
    private val itemActions: ItemActions,
    private val connectivity: ConnectivityStatus,
    private val clock: Clock,
    private val dispatchers: DispatcherProvider
) : ViewModel() {
    private val serverId = MutableStateFlow<String?>(null)
    private val username = MutableStateFlow("")
    private val runner = PageRefreshRunner(connectivity) { id, force -> home.refresh(id, force) }
    private val filter = MutableStateFlow(HomeFilter.All)
    private val openMenu = MutableStateFlow<HomeAction.OpenMenu?>(null)

    /** Emits now, then again at each 5:00, 12:00 and 18:00 of the clock zone, waiting for the computed delay. */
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
                emitAll(
                    combine(home.observeHome(id), filter) { content, chip ->
                        val all = content.toLoaded()
                        val filters = all.availableFilters()
                        // A chip that is gone is forgotten, so it does not come back selected when it refills.
                        val shown = if (chip in filters) chip else HomeFilter.All.also { filter.value = it }
                        Cached(content.isEmptyCache, content.isLibraryEmpty(), all.filteredBy(shown), filters)
                    }
                )
            }
        }
    }.flowOn(dispatchers.default)

    /** The open menu, followed through [ItemActions] so its star and pin entries change in place. */
    private val menu: Flow<HomeMenuUi?> = combine(serverId, openMenu) { id, open -> id to open }
        .flatMapLatest { (id, open) ->
            if (id == null || open == null) {
                flowOf(null)
            } else {
                itemActions.observeMenuState(id, open.target).map { HomeMenuUi(it, open.subtitle, open.artists) }
            }
        }

    val uiState: StateFlow<HomeUiState> = combine(
        greeting,
        username,
        cached,
        runner.session,
        connectivity.state
    ) { greeting, name, cached, session, connection ->
        val content = contentOf(cached, session, connection)
        HomeUiState(
            greeting = greeting,
            username = name,
            content = content,
            isRefreshing = session.isRefreshing,
            showRefreshError = session.showsError(content is HomeUiContent.Loaded, connection),
            filters = if (content is HomeUiContent.Loaded && cached != null) cached.filters else ONLY_ALL
        )
    }.combine(filter) { state, chip -> state.copy(filter = if (chip in state.filters) chip else HomeFilter.All) }
        .combine(menu) { state, open -> state.copy(menu = open) }
        .stateIn(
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
                runner.reset()
                filter.value = HomeFilter.All
                openMenu.value = null
                if (id != null) serve(id)
            }
        }
    }

    fun onAction(action: HomeAction) {
        when (action) {
            HomeAction.Opened -> runner.opened()
            HomeAction.Refresh -> runner.pull()
            HomeAction.Retry -> runner.retry()
            HomeAction.DismissError -> runner.dismissError()
            is HomeAction.SelectFilter -> filter.value = action.filter
            is HomeAction.OpenMenu -> openMenu.value = action
            HomeAction.CloseMenu -> openMenu.value = null
            HomeAction.ToggleFavorite -> onOpenMenu { id, target -> itemActions.toggleFavorite(id, target) }
            HomeAction.TogglePin -> onOpenMenu { id, target -> itemActions.togglePin(id, target) }
        }
    }

    /** Runs [change] on the item of the open menu, as the menu shows it now. A refused change leaves the menu as is. */
    private fun onOpenMenu(change: suspend (String, MenuTarget) -> AppResult<Unit>) {
        val id = serverId.value ?: return
        val target = uiState.value.menu?.target ?: return
        viewModelScope.launch { change(id, target) }
    }

    /** Runs while [id] is the current server: loads the account name, and the shared refresh triggers. */
    private suspend fun serve(id: String): Unit = coroutineScope {
        launch { username.value = loadUsername(id) }
        runner.serve(id)
    }

    private suspend fun loadUsername(id: String): String = withContext(dispatchers.io) {
        (servers.credentials(id) as? AppResult.Success)?.value?.username.orEmpty()
    }

    private fun contentOf(cached: Cached?, session: RefreshSession, connection: ConnectivityState): HomeUiContent =
        when {
            cached == null -> HomeUiContent.Loading
            !cached.isEmptyCache -> if (cached.libraryEmpty) HomeUiContent.EmptyLibrary else cached.loaded
            else -> when (session.emptyState(connection)) {
                null -> HomeUiContent.Loading
                RefreshFailureKind.NoConnection -> HomeUiContent.NoConnectionEmpty
                RefreshFailureKind.ServerUnreachable -> HomeUiContent.ServerUnreachableEmpty
                RefreshFailureKind.LoadFailed -> HomeUiContent.LoadFailed
            }
        }

    private fun greetingNow(): HomeGreeting {
        val hour = Instant.ofEpochMilli(clock.nowEpochMillis()).atZone(clock.zone()).hour
        return when (hour) {
            in MORNING_START_HOUR until AFTERNOON_START_HOUR -> HomeGreeting.Morning
            in AFTERNOON_START_HOUR until EVENING_START_HOUR -> HomeGreeting.Afternoon
            else -> HomeGreeting.Evening
        }
    }

    /** Time until the next 5:00, 12:00 or 18:00 in the clock zone, at least 1 ms. */
    private fun millisToNextBoundary(): Long {
        val zone = clock.zone()
        val now = Instant.ofEpochMilli(clock.nowEpochMillis()).atZone(zone)
        val today = now.toLocalDate()
        val next = listOf(
            today.atTime(MORNING_START_HOUR, 0),
            today.atTime(AFTERNOON_START_HOUR, 0),
            today.atTime(EVENING_START_HOUR, 0),
            today.plusDays(1).atTime(MORNING_START_HOUR, 0)
        ).map { it.atZone(zone) }.first { it.isAfter(now) }
        return Duration.between(now, next).toMillis().coerceAtLeast(1L)
    }
}
