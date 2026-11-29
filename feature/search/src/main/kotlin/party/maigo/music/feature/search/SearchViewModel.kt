package party.maigo.music.feature.search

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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.actions.ItemActions
import party.maigo.music.core.data.search.SearchRepository
import party.maigo.music.core.data.search.arranged
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.model.search.SearchFilter
import party.maigo.music.core.model.search.SearchResults
import party.maigo.music.core.model.search.SearchSort

private const val STOP_TIMEOUT_MILLIS = 5_000L

/** What the user chose: the text, the chip and the sort. */
private data class Selection(val query: String, val querySetKey: Int, val filter: SearchFilter, val sort: SearchSort)

/** The results of one query. */
private data class Answer(val query: String, val results: SearchResults)

/**
 * The search tab of the current server. The repository answers each query (cache at once, then the server after its
 * own debounce); a new query replaces the previous collection with `flatMapLatest`, which cancels it before any
 * call. The chip and the sort are applied here to the last answer (`arranged`), so changing them asks nothing. The
 * search text is never logged.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel
@Inject
constructor(
    servers: ServerRepository,
    private val search: SearchRepository,
    itemActions: ItemActions,
    private val dispatchers: DispatcherProvider
) : ViewModel() {
    private val current = MutableStateFlow<String?>(null)
    private val serverId: StateFlow<String?> = current.asStateFlow()
    private val query = MutableStateFlow("")
    private val querySetKey = MutableStateFlow(0)
    private val filter = MutableStateFlow(SearchFilter.All)
    private val sort = MutableStateFlow(SearchSort.Relevance)
    private val menu = SearchMenu(viewModelScope, serverId, itemActions)

    init {
        viewModelScope.launch {
            servers.observeCurrentServer()
                .map { (it as? ServerState.Present)?.server?.id }
                .distinctUntilChanged()
                .collect { id -> current.value = id }
        }
    }

    private val trimmed: Flow<String> = query.map { it.trim() }.distinctUntilChanged()

    /** The last answer, kept while the next query waits for its first one; null for a blank query. */
    private val answer: Flow<Answer?> = combine(serverId, trimmed, ::Pair).flatMapLatest { (id, text) ->
        if (id == null || text.isEmpty()) {
            flowOf(null)
        } else {
            search.results(id, text).map { Answer(text, it) }
        }
    }

    private val recents: Flow<List<String>> = serverId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else search.observeRecent(id).map { list -> list.map { it.query } }
    }

    private val selection: Flow<Selection> = combine(query, querySetKey, filter, sort, ::Selection)

    val uiState: StateFlow<SearchUiState> = combine(selection, recents, answer, menu.menu, ::stateOf)
        .flowOn(dispatchers.default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SearchUiState())

    fun onAction(action: SearchAction) {
        when (action) {
            is SearchAction.QueryChanged -> query.value = action.text
            SearchAction.Submit -> record(query.value)
            is SearchAction.SelectRecent -> {
                query.value = action.query
                querySetKey.update { it + 1 }
                record(action.query)
            }
            is SearchAction.DeleteRecent -> withServer { id -> search.deleteRecent(id, action.query) }
            SearchAction.ClearRecents -> withServer { id -> search.clearRecent(id) }
            is SearchAction.SelectFilter -> filter.value = action.filter
            is SearchAction.SelectSort -> sort.value = action.sort
            is SearchAction.OpenMenu -> menu.open(action.menu)
            SearchAction.CloseMenu -> menu.close()
            SearchAction.MenuToggleFavorite -> menu.toggleFavorite(uiState.value.menu?.target)
            SearchAction.MenuTogglePin -> menu.togglePin(uiState.value.menu?.target)
        }
    }

    private fun record(text: String) = withServer { id -> search.record(id, text) }

    private fun withServer(change: suspend (String) -> Unit) {
        val id = serverId.value ?: return
        viewModelScope.launch { change(id) }
    }

    private fun stateOf(chosen: Selection, recents: List<String>, answer: Answer?, menu: SearchMenuUi?): SearchUiState {
        val text = chosen.query.trim()
        val results = answer?.results?.arranged(chosen.filter, chosen.sort)?.toUi(chosen.filter)
        val fresh = answer?.takeIf { it.query == text }
        return SearchUiState(
            query = chosen.query,
            querySetKey = chosen.querySetKey,
            filter = chosen.filter,
            sort = chosen.sort,
            recents = recents.toImmutableList(),
            results = results.takeIf { text.isNotEmpty() },
            noResultsFor = text.takeIf { fresh != null && !fresh.results.isServerPending && results?.isEmpty == true },
            busy = fresh?.results?.isServerPending == true,
            menu = menu
        )
    }
}
