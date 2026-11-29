package party.maigo.music.feature.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.actions.ItemActions
import party.maigo.music.core.data.connectivity.ConnectivityState
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.data.favorites.FavoritesRepository
import party.maigo.music.core.data.library.LibraryPreferences
import party.maigo.music.core.data.refresh.PageRefreshRunner
import party.maigo.music.core.data.refresh.RefreshFailureKind
import party.maigo.music.core.data.refresh.RefreshSession
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.model.favorites.FavoriteKind
import party.maigo.music.core.model.favorites.FavoritesSort
import party.maigo.music.core.model.favorites.FavoritesSummary

private const val STOP_TIMEOUT_MILLIS = 5_000L

/** The cached favorites of the chip and the sort they were read for. */
private class Cached(val tab: FavoritesTab, val sort: FavoritesSort, val content: FavoritesContent)

/**
 * The favorites tab of the current server: the cached lists of the chosen chip in the chosen order (kept across
 * launches in [LibraryPreferences]), refreshed by the shared triggers (start of the screen when stale, return of the
 * network, pull, retry). A star waiting in the outbox is already in the lists: a removal is gone, an addition is
 * there with its pending heart. The names of the music are never logged.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FavoritesViewModel
@Inject
constructor(
    servers: ServerRepository,
    private val favorites: FavoritesRepository,
    private val preferences: LibraryPreferences,
    itemActions: ItemActions,
    connectivity: ConnectivityStatus,
    private val dispatchers: DispatcherProvider
) : ViewModel() {
    private val current = MutableStateFlow<String?>(null)
    private val serverId: StateFlow<String?> = current.asStateFlow()
    private val tab = MutableStateFlow(FavoritesTab.Tracks)

    /** The kept sort, null until the preferences are read: the lists are first read in that order, not the default. */
    private val sort = MutableStateFlow<FavoritesSort?>(null)

    /** True once a refresh of the current server ended well in this session: an empty list is then really empty. */
    private val settled = MutableStateFlow(false)
    private val runner = PageRefreshRunner(connectivity) { id, force ->
        favorites.refresh(id, force).also { if (it is AppResult.Success) settled.value = true }
    }
    private val menu = FavoritesMenu(viewModelScope, serverId, itemActions)

    private val cached: Flow<Cached?> = serverId.flatMapLatest { id ->
        flow {
            emit(null)
            if (id != null) {
                emitAll(
                    combine(tab, sort.filterNotNull(), ::Pair).flatMapLatest { (chip, order) ->
                        contentOf(id, chip, order)
                    }
                )
            }
        }
    }.flowOn(dispatchers.default)

    /** True while the favorites page has a stamp, from an earlier session too. */
    private val fetched: Flow<Boolean> = serverId.flatMapLatest { id ->
        if (id == null) flowOf(false) else favorites.observeFetched(id)
    }

    private val known: Flow<Boolean> = combine(settled, fetched) { ended, stamped -> ended || stamped }

    val uiState: StateFlow<FavoritesUiState> = combine(
        cached,
        known,
        runner.session,
        connectivity.state,
        tab,
        ::stateOf
    ).combine(menu.menu) { state, open -> state.copy(menu = open) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), FavoritesUiState())

    init {
        viewModelScope.launch { sort.value = preferences.settings.first().favoritesSort }
        viewModelScope.launch {
            servers.observeCurrentServer()
                .map { (it as? ServerState.Present)?.server?.id }
                .distinctUntilChanged()
                .collect { id -> current.value = id }
        }
        viewModelScope.launch {
            current.collectLatest { id ->
                settled.value = false
                runner.reset()
                if (id != null) runner.serve(id)
            }
        }
    }

    fun onAction(action: FavoritesAction) {
        when (action) {
            FavoritesAction.Opened -> runner.opened()
            FavoritesAction.Refresh -> runner.pull()
            FavoritesAction.Retry -> runner.retry()
            FavoritesAction.DismissError -> runner.dismissError()
            is FavoritesAction.SelectTab -> tab.value = action.tab
            is FavoritesAction.SelectSort -> selectSort(action.sort)
            is FavoritesAction.OpenMenu -> menu.open(action.menu)
            FavoritesAction.CloseMenu -> menu.close()
            FavoritesAction.MenuToggleFavorite -> menu.toggleFavorite(uiState.value.menu?.target)
            FavoritesAction.MenuTogglePin -> menu.togglePin(uiState.value.menu?.target)
        }
    }

    private fun selectSort(order: FavoritesSort) {
        sort.value = order
        viewModelScope.launch { preferences.setFavoritesSort(order) }
    }

    private fun stateOf(
        cached: Cached?,
        known: Boolean,
        session: RefreshSession,
        connection: ConnectivityState,
        chip: FavoritesTab
    ): FavoritesUiState {
        val content = contentOf(cached, known, session, connection)
        return FavoritesUiState(
            tab = cached?.tab ?: chip,
            sort = cached?.sort ?: sort.value ?: FavoritesSort.Default,
            content = content,
            isRefreshing = session.isRefreshing,
            showRefreshError = session.showsError(content.hasRows(), connection)
        )
    }

    private fun contentOf(id: String, chip: FavoritesTab, order: FavoritesSort): Flow<Cached> = when (chip) {
        FavoritesTab.Tracks -> combine(
            favorites.observeTracks(id, order),
            favorites.observeSummary(id, FavoriteKind.Track)
        ) { rows, summary ->
            Cached(
                chip,
                order,
                rows.takeIf { it.isNotEmpty() }?.let {
                    FavoritesContent.Tracks(it.map { row -> row.toUi() }.toImmutableList(), summary.toUi())
                } ?: FavoritesContent.Empty
            )
        }
        FavoritesTab.Albums -> combine(
            favorites.observeAlbums(id, order),
            favorites.observeSummary(id, FavoriteKind.Album)
        ) { rows, summary ->
            Cached(
                chip,
                order,
                rows.takeIf { it.isNotEmpty() }?.let {
                    FavoritesContent.Albums(it.map { row -> row.toUi() }.toImmutableList(), summary.toUi())
                } ?: FavoritesContent.Empty
            )
        }
        FavoritesTab.Artists -> combine(
            favorites.observeArtists(id, order),
            favorites.observeSummary(id, FavoriteKind.Artist)
        ) { rows, summary ->
            Cached(
                chip,
                order,
                rows.takeIf { it.isNotEmpty() }?.let {
                    FavoritesContent.Artists(it.map { row -> row.toUi() }.toImmutableList(), summary.toUi())
                } ?: FavoritesContent.Empty
            )
        }
    }

    /**
     * Rows win over everything. With none, the empty state of the chip once the favorites are known (a refresh ended
     * well, or the page was stamped by an earlier one, so offline an empty chip is still « No favorites »); before
     * that the failure of the refresh (no connection, server unreachable, other) or the loading bar.
     */
    private fun contentOf(
        cached: Cached?,
        known: Boolean,
        session: RefreshSession,
        connection: ConnectivityState
    ): FavoritesContent = when {
        cached == null -> FavoritesContent.Loading
        cached.content != FavoritesContent.Empty -> cached.content
        known -> FavoritesContent.Empty
        else -> when (session.emptyState(connection)) {
            null -> FavoritesContent.Loading
            RefreshFailureKind.NoConnection -> FavoritesContent.NoConnectionEmpty
            RefreshFailureKind.ServerUnreachable -> FavoritesContent.ServerUnreachableEmpty
            RefreshFailureKind.LoadFailed -> FavoritesContent.LoadFailed
        }
    }

    private fun FavoritesContent.hasRows() =
        this is FavoritesContent.Tracks || this is FavoritesContent.Albums || this is FavoritesContent.Artists
}

private fun FavoritesSummary.toUi() = FavoritesMetaUi(count, durationMs)
