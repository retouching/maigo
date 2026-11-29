package party.maigo.music.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import party.maigo.music.core.designsystem.R as DesignR
import party.maigo.music.core.designsystem.component.MaigoEmptyState
import party.maigo.music.core.designsystem.component.MaigoSearchField
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.search.SearchFilter

/** Test tags of the search tab. */
object SearchTags {
    const val LIST = "search_list"
    const val RECENTS = "search_recents"
    const val CHIPS = "search_chips"
    const val SORT = "search_sort"
    const val EMPTY_STATE = "search_empty_state"
}

internal const val TYPE_HEADER = "header"
internal const val TYPE_RECENT = "recent"
internal const val TYPE_TRACK = "track"
internal const val TYPE_ARTIST = "artist"
internal const val TYPE_ALBUM = "album"
internal const val TYPE_EMPTY = "empty"

private val EmptyStateTop = 70.dp

/** What a tap or a long press does. Stable: the lambdas come from the caller of the screen. */
@Immutable
internal class SearchTargets(
    val onAction: (SearchAction) -> Unit,
    private val onOpenAlbum: (String) -> Unit,
    private val onOpenArtist: (String) -> Unit,
    val menuLabel: String
) {
    /** Opening a result keeps the query as a recent search. */
    fun openAlbum(id: String) {
        onAction(SearchAction.Submit)
        onOpenAlbum(id)
    }

    fun openArtist(id: String) {
        onAction(SearchAction.Submit)
        onOpenArtist(id)
    }

    fun menu(menu: SearchMenuUi) = onAction(SearchAction.OpenMenu(menu))
}

/**
 * The search tab (validated mockups 6.1 to 6.6): the title and the field, then the recent searches while the field is
 * empty, or the chips (All / Tracks / Artists / Albums, the sort at their end) over the results. A tap on an artist or
 * an album opens its page; a track opens nothing; « … » and a long press open the menu. Offline the cache answers
 * with no mention (the connectivity banner says it).
 */
@Composable
fun SearchScreen(
    state: SearchUiState,
    onAction: (SearchAction) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val menuLabel = stringResource(DesignR.string.maigo_more_actions)
    val targets = remember(onAction, onOpenAlbum, onOpenArtist, menuLabel) {
        SearchTargets(onAction, onOpenAlbum, onOpenArtist, menuLabel)
    }
    val field = rememberTextFieldState(state.query)
    SyncField(field, state, onAction)
    Box(modifier = modifier.fillMaxSize().background(MaigoTheme.colors.background)) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            SearchHeader(field, state, targets)
            SearchBody(state, targets)
        }
        state.menu?.let { menu -> SearchMenuSheet(menu, targets) }
    }
}

/**
 * The field tells the view model what is typed (its restored text too, after the process died); the view model sets
 * the field only for a recent search.
 */
@Composable
private fun SyncField(field: TextFieldState, state: SearchUiState, onAction: (SearchAction) -> Unit) {
    var applied by rememberSaveable { mutableIntStateOf(state.querySetKey) }
    LaunchedEffect(state.querySetKey) {
        if (state.querySetKey != applied) {
            applied = state.querySetKey
            field.setTextAndPlaceCursorAtEnd(state.query)
        }
    }
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }
            .distinctUntilChanged()
            .collect { onAction(SearchAction.QueryChanged(it)) }
    }
}

@Composable
private fun SearchHeader(field: TextFieldState, state: SearchUiState, targets: SearchTargets) {
    val sizes = MaigoTheme.sizes
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.touchTarget)
            .padding(horizontal = sizes.screenHorizontalPadding),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = stringResource(R.string.search_title),
            style = MaigoTheme.typography.displaySmall,
            color = MaigoTheme.colors.text,
            modifier = Modifier.semantics { heading() }
        )
    }
    MaigoSearchField(
        state = field,
        placeholder = stringResource(R.string.search_placeholder),
        onSearch = { targets.onAction(SearchAction.Submit) },
        modifier = Modifier.padding(horizontal = sizes.screenHorizontalPadding),
        busy = state.busy
    )
    if (state.isSearching) {
        Spacer(Modifier.height(MaigoTheme.spacing.s8))
        SearchChips(state, targets.onAction)
    }
}

@Composable
private fun SearchBody(state: SearchUiState, targets: SearchTargets) {
    val listState = rememberLazyListState()
    LaunchedEffect(state.filter, state.sort) { listState.scrollToItem(0) }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag(SearchTags.LIST),
        contentPadding = PaddingValues(bottom = MaigoTheme.sizes.screenBottomPadding)
    ) {
        val results = state.results
        when {
            !state.isSearching -> recents(state, targets)
            state.noResultsFor != null -> item(key = "empty", contentType = TYPE_EMPTY) {
                MaigoEmptyState(
                    icon = MaigoIcons.Search,
                    title = stringResource(R.string.search_no_results),
                    body = stringResource(state.filter.noResultsBody(), state.noResultsFor),
                    modifier = Modifier.padding(top = EmptyStateTop).testTag(SearchTags.EMPTY_STATE)
                )
            }
            results != null -> results(results, state.filter, targets)
        }
    }
}

private fun SearchFilter.noResultsBody(): Int = when (this) {
    SearchFilter.All -> R.string.search_no_results_all
    SearchFilter.Tracks -> R.string.search_no_results_tracks
    SearchFilter.Artists -> R.string.search_no_results_artists
    SearchFilter.Albums -> R.string.search_no_results_albums
}

internal fun LazyListScope.recents(state: SearchUiState, targets: SearchTargets) {
    if (state.recents.isEmpty()) return
    item(key = "recents-header", contentType = TYPE_HEADER) {
        HeaderRow(
            title = stringResource(R.string.search_recent),
            actionLabel = stringResource(R.string.search_clear),
            onAction = { targets.onAction(SearchAction.ClearRecents) },
            modifier = Modifier.testTag(SearchTags.RECENTS)
        )
    }
    items(items = state.recents, key = { "recent-$it" }, contentType = { TYPE_RECENT }) { text ->
        RecentRow(text, targets.onAction)
    }
}
