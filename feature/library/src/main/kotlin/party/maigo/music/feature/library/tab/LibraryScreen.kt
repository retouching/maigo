package party.maigo.music.feature.library.tab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import party.maigo.music.core.designsystem.R as DesignR
import party.maigo.music.core.designsystem.component.MaigoNotificationHost
import party.maigo.music.core.designsystem.component.MaigoPullToRefreshBox
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.library.PinKind
import party.maigo.music.feature.library.R

/** Test tags of the library tab. */
object LibraryTags {
    const val LIST = "library_list"
    const val PINS = "library_pins"
    const val TOOLBAR = "library_toolbar"
    const val SKELETON = "library_skeleton"
    const val EMPTY_STATE = "library_empty_state"
    const val FOOTER = "library_footer"
    const val REFRESH_ERROR = "library_refresh_error"
    const val FILTER_SHEET = "library_filter_sheet"
}

internal const val TYPE_PINS = "pins"
internal const val TYPE_TABS = "tabs"
internal const val TYPE_TOOLBAR = "toolbar"
internal const val TYPE_EMPTY = "empty"
internal const val TYPE_FOOTER = "footer"

/** How long a pull waits for its load to start before it drops the indicator (a list that has nothing to load). */
private const val PULL_START_TIMEOUT_MILLIS = 1_000L

/** What a tap or a long press in the library does. Stable: the lambdas come from the caller of the screen. */
@Immutable
internal class LibraryTargets(
    val onAction: (LibraryAction) -> Unit,
    val onOpenAlbum: (String) -> Unit,
    val onOpenArtist: (String) -> Unit,
    val onOpenPlaylist: (String) -> Unit,
    val menuLabel: String
) {
    fun open(row: LibraryRowUi) = when (row) {
        is LibraryRowUi.Album -> onOpenAlbum(row.id)
        is LibraryRowUi.Artist -> onOpenArtist(row.id)
        is LibraryRowUi.Playlist -> onOpenPlaylist(row.id)
        is LibraryRowUi.Track -> Unit
    }

    fun open(pin: PinTileUi) = when (pin.kind) {
        PinKind.Album -> onOpenAlbum(pin.id)
        PinKind.Artist -> onOpenArtist(pin.id)
        PinKind.Playlist -> onOpenPlaylist(pin.id)
    }

    fun menu(menu: LibraryMenuUi) = onAction(LibraryAction.OpenMenu(menu))
}

/**
 * The library tab (validated mockups 7.1 to 7.10): the title, then one list inside a pull to refresh holding the
 * pinned tiles, the Albums / Artists / Playlists / Tracks chips, the toolbar (filters, sort, list or grid for the
 * albums) and the paged rows. The refresh error slides in over the top; the « … » menu and the filter sheet open in
 * bottom sheets. A tap opens the album, artist or playlist page (a track: nothing yet); « … » and a long press open
 * the menu.
 *
 * The list is retried (never refreshed) when the connection comes back ([LibraryUiState.retryKey]), so it goes on
 * from where it stopped. It is refreshed by a pull, and when the screen starts again on a list over 15 minutes old
 * ([LibraryUiState.staleKey], once per key: coming back to the composition does not refresh again).
 */
@Suppress("LongParameterList", "LongMethod")
@Composable
fun LibraryScreen(
    state: LibraryUiState,
    items: LazyPagingItems<LibraryRowUi>,
    onAction: (LibraryAction) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val menuLabel = stringResource(DesignR.string.maigo_more_actions)
    val targets = remember(onAction, onOpenAlbum, onOpenArtist, onOpenPlaylist, menuLabel) {
        LibraryTargets(onAction, onOpenAlbum, onOpenArtist, onOpenPlaylist, menuLabel)
    }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    var pulled by remember { mutableStateOf(false) }
    val loads = items.loadState
    val failure = loads.failure()
    val body = libraryBodyOf(state, items.itemCount, loads)

    LaunchedEffect(state.retryKey) { if (state.retryKey > 0) items.retry() }
    var refreshedStale by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(state.staleKey) {
        // A new view model (process restored) counts from 0 again.
        if (state.staleKey < refreshedStale) refreshedStale = state.staleKey
        if (state.staleKey > refreshedStale) {
            refreshedStale = state.staleKey
            if (items.loadState.refresh !is LoadState.Loading) items.refresh()
        }
    }
    LaunchedEffect(failure) { failure?.let { onAction(LibraryAction.LoadFailed(it)) } }
    if (pulled) {
        LaunchedEffect(Unit) {
            // The indicator stays while the refresh the pull started runs.
            withTimeoutOrNull(PULL_START_TIMEOUT_MILLIS) {
                snapshotFlow { items.loadState.refresh is LoadState.Loading }.first { it }
            }
            snapshotFlow { items.loadState.refresh is LoadState.Loading }.first { !it }
            pulled = false
        }
    }
    val onRefresh = {
        pulled = true
        onAction(LibraryAction.Refresh)
        items.refresh()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaigoTheme.colors.background)
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            LibraryTitle()
            MaigoPullToRefreshBox(isRefreshing = pulled, onRefresh = onRefresh, modifier = Modifier.weight(1f)) {
                LibraryList(
                    state = state,
                    items = items,
                    body = body,
                    targets = targets,
                    onRefresh = onRefresh,
                    onOpenFilters = { sheetOpen = true }
                )
            }
        }
        // A failed page, or a background load that stopped on an error.
        val showError = state.showRefreshError &&
            (failure != null || state.list.backgroundFailed) &&
            body == LibraryBody.Items
        MaigoNotificationHost(
            visible = showError,
            text = stringResource(R.string.library_refresh_error),
            actionLabel = stringResource(R.string.library_retry),
            onAction = {
                items.retry()
                onAction(LibraryAction.Retry)
            },
            onDismiss = { onAction(LibraryAction.DismissError) },
            modifier = Modifier
                .statusBarsPadding()
                .then(if (showError) Modifier.testTag(LibraryTags.REFRESH_ERROR) else Modifier)
        )
        state.menu?.let { menu -> LibraryMenu(menu, targets) }
        if (sheetOpen && state.offersFilters) {
            LibraryFilterSheet(sheet = state.sheet, onAction = onAction, onDismiss = { sheetOpen = false })
        }
    }
}

@Composable
private fun LibraryTitle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MaigoTheme.sizes.touchTarget)
            .padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = stringResource(R.string.library_title),
            style = MaigoTheme.typography.displaySmall,
            color = MaigoTheme.colors.text,
            modifier = Modifier.semantics { heading() }
        )
    }
}

@Suppress("LongParameterList")
@Composable
private fun LibraryList(
    state: LibraryUiState,
    items: LazyPagingItems<LibraryRowUi>,
    body: LibraryBody,
    targets: LibraryTargets,
    onRefresh: () -> Unit,
    onOpenFilters: () -> Unit
) {
    val gridState = rememberLazyGridState()
    val queryKey = "${state.tab}|${state.sort}|${state.filters}"
    var shownQuery by rememberSaveable { mutableStateOf(queryKey) }
    LaunchedEffect(queryKey) {
        // Another tab, sort or filter starts at the top; coming back to the screen keeps the place.
        if (queryKey != shownQuery) {
            shownQuery = queryKey
            gridState.scrollToItem(0)
        }
    }
    val refreshLabel = stringResource(R.string.library_action_refresh)
    val loadingLabel = stringResource(DesignR.string.maigo_loading)
    val loading = body == LibraryBody.Loading
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        state = gridState,
        modifier = Modifier
            .fillMaxSize()
            .testTag(LibraryTags.LIST)
            .semantics {
                // Pull is a gesture: screen readers get the same refresh as a custom action.
                customActions = listOf(
                    CustomAccessibilityAction(refreshLabel) {
                        onRefresh()
                        true
                    }
                )
                if (loading) {
                    contentDescription = loadingLabel
                    liveRegion = LiveRegionMode.Polite
                }
            },
        contentPadding = PaddingValues(bottom = MaigoTheme.sizes.screenBottomPadding)
    ) {
        if (state.pins.isNotEmpty() && body != LibraryBody.EmptyLibrary) {
            fullItem(key = "pins", contentType = TYPE_PINS) { PinsRow(state, targets) }
        }
        fullItem(key = "tabs", contentType = TYPE_TABS) { TabChips(state.tab, targets.onAction) }
        if (body.showsToolbar()) {
            fullItem(key = "toolbar", contentType = TYPE_TOOLBAR) {
                Toolbar(
                    state = state,
                    // Nothing loads after a failure until a retry: the bar would slide for nothing.
                    loadingBar = state.list.loadingBar && items.loadState.failure() == null,
                    onAction = targets.onAction,
                    onOpenFilters = onOpenFilters
                )
            }
        }
        when (body) {
            LibraryBody.Loading -> skeletonItems(grid = state.grid)
            LibraryBody.Items -> {
                rows(items, state.grid, targets)
                state.list.offlineCount?.let { count ->
                    fullItem(key = "footer", contentType = TYPE_FOOTER) { OfflineFooter(state.tab, count) }
                }
            }
            LibraryBody.EmptyList -> Unit
            else -> fullItem(key = "empty-$body", contentType = TYPE_EMPTY) {
                LibraryEmptyState(body = body, tab = state.tab, onAction = targets.onAction, onRetry = {
                    items.retry()
                })
            }
        }
    }
}

/** The toolbar shows over the rows, their loading and « No results »; the empty and failure states stand alone. */
private fun LibraryBody.showsToolbar() = this == LibraryBody.Items ||
    this == LibraryBody.Loading ||
    this == LibraryBody.NoResults ||
    this == LibraryBody.EmptyList

internal fun LazyGridScope.fullItem(key: String, contentType: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = contentType) { content() }

private fun LazyGridScope.rows(items: LazyPagingItems<LibraryRowUi>, grid: Boolean, targets: LibraryTargets) {
    items(
        count = items.itemCount,
        key = items.itemKey { it.key },
        span = { GridItemSpan(if (grid) 1 else maxLineSpan) },
        contentType = items.itemContentType { it.contentType(grid) }
    ) { index ->
        val row = items[index] ?: return@items
        LibraryRow(row = row, grid = grid, column = index % 2, targets = targets)
    }
}

private fun LibraryRowUi.contentType(grid: Boolean): String = when (this) {
    is LibraryRowUi.Album -> if (grid) "album-card" else "album-row"
    is LibraryRowUi.Artist -> "artist"
    is LibraryRowUi.Playlist -> "playlist"
    is LibraryRowUi.Track -> "track"
}
