package party.maigo.music.feature.library.tab

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.actions.ItemActions
import party.maigo.music.core.data.connectivity.ConnectivityState
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.data.library.LibraryListState
import party.maigo.music.core.data.library.LibraryLoadException
import party.maigo.music.core.data.library.LibraryMode
import party.maigo.music.core.data.library.LibraryPreferences
import party.maigo.music.core.data.library.LibraryRepository
import party.maigo.music.core.data.library.LibrarySettings
import party.maigo.music.core.data.pins.PinsRepository
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.library.Decade
import party.maigo.music.core.model.library.Genre
import party.maigo.music.core.model.library.LibraryFilters
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab
import party.maigo.music.core.model.library.LibraryViewMode
import party.maigo.music.feature.library.detail.DetailMenu
import party.maigo.music.feature.library.navigation.LibraryDestination

private const val STOP_TIMEOUT_MILLIS = 5_000L
private const val KEY_RECEIVED = "library_received"
private const val KEY_TAB = "library_tab"
private const val KEY_FAVORITES = "library_favorites"
private const val KEY_DECADES = "library_decades"
private const val KEY_GENRES = "library_genres"

/** The tab and the filters shown; the sort and the album view come from [LibraryPreferences]. */
internal data class LibrarySelection(val tab: LibraryTab, val filters: LibraryFilters)

/** One list the repository serves. */
private data class ListQuery(
    val serverId: String,
    val tab: LibraryTab,
    val sort: LibrarySort,
    val filters: LibraryFilters
)

/**
 * The library tab of the current server: pins, the four lists (paged from the repository, mapped off the main
 * thread and cached in the view model), filters, sorts and the album view. The sort of each tab and the album view
 * are kept in [LibraryPreferences]; the tab and the filters live in the saved state of the screen. A genre or a
 * decade received from the home ([LibraryDestination]) replaces the filters once and opens the Albums list.
 *
 * The rows are mapped on `DispatcherProvider.default` (the scope the cache collects in), never on the main thread.
 * The list itself is retried by the screen ([LibraryUiState.retryKey] grows when the connection comes back),
 * refreshed when the screen starts again on a list more than 15 minutes old ([LibraryUiState.staleKey]) and by its
 * pull. Names of the music are never logged.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel
@Suppress("LongParameterList")
@Inject
constructor(
    private val savedStateHandle: SavedStateHandle,
    servers: ServerRepository,
    private val library: LibraryRepository,
    private val preferences: LibraryPreferences,
    pins: PinsRepository,
    itemActions: ItemActions,
    private val connectivity: ConnectivityStatus,
    private val dispatchers: DispatcherProvider
) : ViewModel() {
    private val destination = savedStateHandle.toRoute<LibraryDestination>()

    /** The exact decade set by the home (« 1990 to 1999 »), offered in the sheet next to the usual ones. */
    private val receivedDecade: Decade? = destination.decade?.let(Decade::fromKey)?.takeIf { it is Decade.Exact }

    private val selection = MutableStateFlow(initialSelection())

    private val serverId: StateFlow<String?> = servers.observeCurrentServer()
        .map { (it as? ServerState.Present)?.server?.id }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val settings: StateFlow<LibrarySettings?> = preferences.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val query: Flow<ListQuery> = combine(serverId, selection, settings) { id, chosen, kept ->
        if (id == null || kept == null) {
            null
        } else {
            ListQuery(id, chosen.tab, kept.sortOf(chosen.tab), chosen.filters.forTab(chosen.tab))
        }
    }.filterNotNull().distinctUntilChanged()

    private val currentQuery: StateFlow<ListQuery?> = query.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * The rows of the current list. Cached in the view model, so a return to the tab keeps them. The cache collects
     * in the view model's scope on `default`: `PagingData.map` runs where it is collected, so the rows (gradients,
     * durations, menus) are mapped off the main thread.
     */
    val pages: Flow<PagingData<LibraryRowUi>> = query
        .flatMapLatest { q -> library.pages(q.serverId, q.tab, q.sort, q.filters) }
        .map { data -> data.map { it.toRow() } }
        .cachedIn(viewModelScope + dispatchers.default)

    private val menu = DetailMenu(viewModelScope, serverId, itemActions)
    private val menuSubtitle = MutableStateFlow<LibraryMenuSubtitle?>(null)
    private val notice = MutableStateFlow(false)
    private val retryKey = MutableStateFlow(0)
    private val staleKey = MutableStateFlow(0)

    /** False until the first start: the pager's first load already checks the age of a new list. */
    private var started = false
    private var lastFailure: Throwable? = null

    private val listState: StateFlow<LibraryListState?> = query.flatMapLatest { q ->
        flow {
            emit(null)
            emitAll(library.observeListState(q.serverId, q.tab, q.sort, q.filters))
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val sheetSource: Flow<List<Genre>> = serverId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else library.observeGenres(id)
    }

    private val pinTiles = serverId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else pins.observePins(id).map { list -> list.map { it.toTile() } }
    }.flowOn(dispatchers.default)

    private val emptyLibrary = serverId.flatMapLatest { id ->
        if (id == null) flowOf(false) else library.observeIsEmptyLibrary(id)
    }

    private val openMenu: Flow<LibraryMenuUi?> = combine(menu.menu, menuSubtitle) { shown, subtitle ->
        shown?.let { LibraryMenuUi(it, subtitle ?: LibraryMenuSubtitle.Text(it.subtitle)) }
    }

    private val head = combine(selection, settings, sheetSource) { chosen, kept, genres ->
        val sort = kept?.sortOf(chosen.tab) ?: LibrarySort.Default
        LibraryUiState(
            tab = chosen.tab,
            sort = sort,
            sorts = chosen.tab.sorts.toImmutableList(),
            viewMode = kept?.albumViewMode ?: LibraryViewMode.Grid,
            filters = chosen.filters.forTab(chosen.tab),
            sheet = sheetOf(chosen, genres)
        )
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        head,
        combine(pinTiles, emptyLibrary, listState, ::Triple),
        connectivity.state,
        combine(notice, retryKey, staleKey, ::Triple),
        openMenu
    ) { top, (tiles, empty, list), connection, (shown, retries, stale), opened ->
        top.copy(
            pins = tiles.toImmutableList(),
            emptyLibrary = empty,
            connection = connection,
            list = listUiOf(list, connection),
            showRefreshError = shown && connection == ConnectivityState.Online,
            retryKey = retries,
            staleKey = stale,
            menu = opened
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LibraryUiState())

    init {
        viewModelScope.launch {
            var previous: ConnectivityState? = null
            connectivity.state.collect { now ->
                val before = previous
                previous = now
                if (before != null && reconnected(before, now)) retryKey.update { it + 1 }
            }
        }
        viewModelScope.launch { serverId.collect { menuSubtitle.value = null } }
        viewModelScope.launch {
            // A background load that stopped on an error shows the notification like a failed page.
            listState.map { it?.failure }.distinctUntilChanged().filterNotNull().collect { noticeFor(it) }
        }
    }

    @Suppress("CyclomaticComplexMethod")
    fun onAction(action: LibraryAction) {
        when (action) {
            LibraryAction.Opened -> {
                refreshGenres(force = false)
                checkStale()
            }
            LibraryAction.Refresh -> refreshGenres(force = true)
            is LibraryAction.SelectTab -> select { it.copy(tab = action.tab) }
            is LibraryAction.SelectSort -> viewModelScope.launch {
                preferences.setSort(selection.value.tab, action.sort)
            }
            LibraryAction.ToggleViewMode -> viewModelScope.launch {
                val current = settings.value?.albumViewMode ?: LibraryViewMode.Grid
                preferences.setAlbumViewMode(
                    if (current == LibraryViewMode.Grid) LibraryViewMode.List else LibraryViewMode.Grid
                )
            }
            is LibraryAction.SetFavoritesOnly -> filter { it.copy(favoritesOnly = action.on) }
            is LibraryAction.ToggleDecade -> filter { it.copy(decades = it.decades.toggled(action.decade)) }
            is LibraryAction.ToggleGenre -> filter { it.copy(genres = it.genres.toggled(action.genre)) }
            LibraryAction.ClearFilters -> filter { LibraryFilters.None }
            is LibraryAction.LoadFailed -> failed(action.cause)
            LibraryAction.DismissError -> notice.value = false
            LibraryAction.Retry -> {
                // The screen retries its failed pages itself; the background loading starts again only when it is
                // the one that stopped on an error, so a healthy loading is not cut.
                notice.value = false
                val q = currentQuery.value
                if (q != null && listState.value?.failure != null) library.resume(q.serverId, q.tab, q.sort, q.filters)
            }
            is LibraryAction.OpenMenu -> {
                menuSubtitle.value = action.menu.subtitle
                menu.open(action.menu.menu)
            }
            LibraryAction.CloseMenu -> menu.close()
            LibraryAction.MenuToggleFavorite -> menu.toggleFavorite(uiState.value.menu?.menu?.target)
            LibraryAction.MenuTogglePin -> menu.togglePin(uiState.value.menu?.menu?.target)
        }
    }

    /** Back on the screen (another tab, the background): a list over 15 minutes old is refreshed by the screen. */
    private fun checkStale() {
        if (!started) {
            started = true
            return
        }
        val q = currentQuery.value ?: return
        viewModelScope.launch {
            if (library.isStale(q.serverId, q.tab, q.sort, q.filters)) staleKey.update { it + 1 }
        }
    }

    private fun refreshGenres(force: Boolean) {
        val id = serverId.value ?: return
        viewModelScope.launch { library.refreshGenres(id, force) }
    }

    /**
     * A page failed. The notification shows only for a failure while online (offline, the banner already says it),
     * once per failure: the screen reports the same error again when it comes back to the tab. Rejected credentials
     * sign the server out elsewhere.
     */
    private fun failed(cause: Throwable) {
        if (cause === lastFailure) return
        lastFailure = cause
        noticeFor((cause as? LibraryLoadException)?.error)
    }

    private fun noticeFor(error: DomainError?) {
        notice.value = connectivity.current() == ConnectivityState.Online && error != DomainError.Unauthorized
    }

    private fun filter(change: (LibraryFilters) -> LibraryFilters) = select { it.copy(filters = change(it.filters)) }

    private fun select(change: (LibrarySelection) -> LibrarySelection) {
        val next = change(selection.value)
        selection.value = next
        save(next)
    }

    private fun initialSelection(): LibrarySelection {
        val received = destination.genre != null || destination.decade != null
        if (received && savedStateHandle.get<Boolean>(KEY_RECEIVED) != true) {
            savedStateHandle[KEY_RECEIVED] = true
            val chosen = LibrarySelection(
                tab = LibraryTab.Albums,
                filters = LibraryFilters(
                    genres = setOfNotNull(destination.genre?.takeIf { it.isNotBlank() }),
                    decades = setOfNotNull(destination.decade?.let(Decade::fromKey))
                )
            )
            save(chosen)
            return chosen
        }
        return LibrarySelection(
            tab = LibraryTab.entries.firstOrNull { it.name == savedStateHandle.get<String>(KEY_TAB) }
                ?: LibraryTab.Albums,
            filters = LibraryFilters(
                favoritesOnly = savedStateHandle.get<Boolean>(KEY_FAVORITES) == true,
                decades = savedStateHandle.get<ArrayList<String>>(KEY_DECADES).orEmpty()
                    .mapNotNull(Decade::fromKey).toSet(),
                genres = savedStateHandle.get<ArrayList<String>>(KEY_GENRES).orEmpty().toSet()
            )
        )
    }

    private fun save(chosen: LibrarySelection) {
        savedStateHandle[KEY_TAB] = chosen.tab.name
        savedStateHandle[KEY_FAVORITES] = chosen.filters.favoritesOnly
        savedStateHandle[KEY_DECADES] = ArrayList(chosen.filters.decades.map { it.key })
        savedStateHandle[KEY_GENRES] = ArrayList(chosen.filters.genres)
    }

    private fun sheetOf(chosen: LibrarySelection, genres: List<Genre>): LibraryFilterSheetUi {
        val filters = chosen.filters
        val decades = if (chosen.tab == LibraryTab.Albums || chosen.tab == LibraryTab.Tracks) {
            val exact = (listOfNotNull(receivedDecade) + filters.decades.filterIsInstance<Decade.Exact>()).distinct()
            (Decade.Choices + exact).map { LibraryChoice(it, it in filters.decades) }
        } else {
            emptyList()
        }
        val known = genres.map { it.name }
        val names = filters.genres.filterNot { it in known }.sorted() + known
        return LibraryFilterSheetUi(
            favoritesOnly = filters.favoritesOnly,
            decades = decades.toImmutableList(),
            genres = names.map { LibraryChoice(it, it in filters.genres) }.toImmutableList()
        )
    }
}

private fun <T> Set<T>.toggled(value: T): Set<T> = if (value in this) this - value else this + value

/** Leaving « no connection », or the server answering again: the list goes on where it stopped. */
private fun reconnected(before: ConnectivityState, now: ConnectivityState): Boolean =
    before != now && (before == ConnectivityState.NoConnection || now == ConnectivityState.Online)

/**
 * The bar while a source loads in the background in arrival order, online and without a failure of that loading:
 * offline, unreachable or after an error nothing loads until the connection comes back or « Retry » (the screen also
 * hides it on a failed page). The footer shows without a
 * connection, when the list holds only what the device kept: the whole cache ([LibraryMode.Cache]), or a server list
 * that did not load to its end.
 */
private fun listUiOf(state: LibraryListState?, connection: ConnectivityState): LibraryListUi {
    if (state == null) return LibraryListUi()
    val offline = connection == ConnectivityState.NoConnection
    return LibraryListUi(
        ready = true,
        loadingBar = !state.sortApplied && connection == ConnectivityState.Online && state.failure == null,
        backgroundFailed = state.failure != null,
        complete = state.complete,
        offlineCount = state.count.takeIf {
            it > 0 && offline && (state.mode == LibraryMode.Cache || !state.complete)
        }
    )
}
