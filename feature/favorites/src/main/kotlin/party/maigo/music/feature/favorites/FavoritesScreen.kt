package party.maigo.music.feature.favorites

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
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import party.maigo.music.core.designsystem.R as DesignR
import party.maigo.music.core.designsystem.component.MaigoNotificationHost
import party.maigo.music.core.designsystem.component.MaigoPullToRefreshBox
import party.maigo.music.core.designsystem.theme.MaigoTheme

/** Test tags of the favorites tab. */
object FavoritesTags {
    const val LIST = "favorites_list"
    const val CHIPS = "favorites_chips"
    const val SORT = "favorites_sort"
    const val ACTIONS = "favorites_actions"
    const val EMPTY_STATE = "favorites_empty_state"
    const val REFRESH_ERROR = "favorites_refresh_error"
    const val LOADING = "favorites_loading"
}

internal const val TYPE_CHIPS = "chips"
internal const val TYPE_ACTIONS = "actions"
internal const val TYPE_LOADING = "loading"
internal const val TYPE_EMPTY = "empty"
internal const val TYPE_TRACK = "track"
internal const val TYPE_ALBUM = "album"
internal const val TYPE_ARTIST = "artist"

/** What a tap or a long press does. Stable: the lambdas come from the caller of the screen. */
@Immutable
internal class FavoritesTargets(
    val onAction: (FavoritesAction) -> Unit,
    val onOpenAlbum: (String) -> Unit,
    val onOpenArtist: (String) -> Unit,
    val menuLabel: String
) {
    fun menu(menu: FavoritesMenuUi) = onAction(FavoritesAction.OpenMenu(menu))
}

/**
 * The favorites tab (validated mockups 8.1 to 8.5): the title, the chips Tracks / Albums / Artists with the sort
 * button at their end, then the action row of an album (download, « 6 tracks, 24 min », shuffle and play, the last
 * two disabled until playback exists; no heart and no « … » since everything here is a favorite) and the list of the
 * chip: track rows, a two column grid of albums or round artist rows. A pending removal is gone at once; a pending
 * addition shows its gray heart with a clock. A tap on an album or an artist opens its page; « … » and a long press
 * open the menu. The list sits in a pull to refresh; the refresh error slides in over the top.
 */
@Composable
fun FavoritesScreen(
    state: FavoritesUiState,
    onAction: (FavoritesAction) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val menuLabel = stringResource(DesignR.string.maigo_more_actions)
    val targets = remember(onAction, onOpenAlbum, onOpenArtist, menuLabel) {
        FavoritesTargets(onAction, onOpenAlbum, onOpenArtist, menuLabel)
    }
    Box(modifier = modifier.fillMaxSize().background(MaigoTheme.colors.background)) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            FavoritesTitle()
            MaigoPullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = { onAction(FavoritesAction.Refresh) },
                modifier = Modifier.weight(1f)
            ) {
                FavoritesList(state, targets)
            }
        }
        MaigoNotificationHost(
            visible = state.showRefreshError,
            text = stringResource(R.string.favorites_refresh_error),
            actionLabel = stringResource(R.string.favorites_retry),
            onAction = { onAction(FavoritesAction.Retry) },
            onDismiss = { onAction(FavoritesAction.DismissError) },
            modifier = Modifier
                .statusBarsPadding()
                .then(if (state.showRefreshError) Modifier.testTag(FavoritesTags.REFRESH_ERROR) else Modifier)
        )
        state.menu?.let { menu -> FavoritesMenuSheet(menu, targets) }
    }
}

@Composable
private fun FavoritesTitle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MaigoTheme.sizes.touchTarget)
            .padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = stringResource(R.string.favorites_title),
            style = MaigoTheme.typography.displaySmall,
            color = MaigoTheme.colors.text,
            modifier = Modifier.semantics { heading() }
        )
    }
}

@Composable
private fun FavoritesList(state: FavoritesUiState, targets: FavoritesTargets) {
    val gridState = rememberLazyGridState()
    val queryKey = "${state.tab}|${state.sort}"
    var shownQuery by rememberSaveable { mutableStateOf(queryKey) }
    LaunchedEffect(queryKey) {
        // Another chip or sort starts at the top; coming back to the screen keeps the place.
        if (queryKey != shownQuery) {
            shownQuery = queryKey
            gridState.scrollToItem(0)
        }
    }
    val refreshLabel = stringResource(R.string.favorites_action_refresh)
    val loadingLabel = stringResource(DesignR.string.maigo_loading)
    val loading = state.content == FavoritesContent.Loading
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        state = gridState,
        modifier = Modifier
            .fillMaxSize()
            .testTag(FavoritesTags.LIST)
            .semantics {
                // Pull is a gesture: screen readers get the same refresh as a custom action.
                customActions = listOf(
                    CustomAccessibilityAction(refreshLabel) {
                        targets.onAction(FavoritesAction.Refresh)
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
        fullItem(key = "chips", contentType = TYPE_CHIPS) { FavoritesChips(state, targets.onAction) }
        when (val content = state.content) {
            FavoritesContent.Loading -> fullItem(key = "loading", contentType = TYPE_LOADING) { LoadingRow() }
            is FavoritesContent.Tracks -> {
                actionRow(content.meta, FavoritesTab.Tracks)
                tracks(content, targets)
            }
            is FavoritesContent.Albums -> {
                actionRow(content.meta, FavoritesTab.Albums)
                albums(content, targets)
            }
            is FavoritesContent.Artists -> {
                actionRow(content.meta, FavoritesTab.Artists)
                artists(content, targets)
            }
            else -> fullItem(key = "empty-$content", contentType = TYPE_EMPTY) {
                FavoritesEmptyState(content, state.tab, targets.onAction)
            }
        }
    }
}

internal fun LazyGridScope.fullItem(key: String, contentType: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = contentType) { content() }

/** The tab keys the item, so another chip never reuses the row. */
private fun LazyGridScope.actionRow(meta: FavoritesMetaUi, tab: FavoritesTab) =
    fullItem(key = "actions-$tab", contentType = TYPE_ACTIONS) { FavoritesActionRow(meta, tab) }

private fun LazyGridScope.tracks(content: FavoritesContent.Tracks, targets: FavoritesTargets) {
    items(
        items = content.rows,
        key = { it.key },
        span = { GridItemSpan(maxLineSpan) },
        contentType = { TYPE_TRACK }
    ) { TrackFavorite(it, targets) }
}

private fun LazyGridScope.albums(content: FavoritesContent.Albums, targets: FavoritesTargets) {
    itemsIndexed(
        items = content.rows,
        key = { _, row -> row.key },
        contentType = { _, _ -> TYPE_ALBUM }
    ) { index, row -> AlbumFavorite(row, column = index % 2, targets = targets) }
}

private fun LazyGridScope.artists(content: FavoritesContent.Artists, targets: FavoritesTargets) {
    items(
        items = content.rows,
        key = { it.key },
        span = { GridItemSpan(maxLineSpan) },
        contentType = { TYPE_ARTIST }
    ) { ArtistFavorite(it, targets) }
}
