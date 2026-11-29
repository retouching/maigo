package party.maigo.music.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import party.maigo.music.core.designsystem.R as DesignR
import party.maigo.music.core.designsystem.component.MaigoAlbumCard
import party.maigo.music.core.designsystem.component.MaigoBottomBar
import party.maigo.music.core.designsystem.component.MaigoBottomBarItem
import party.maigo.music.core.designsystem.component.MaigoCover
import party.maigo.music.core.designsystem.component.MaigoEmptyState
import party.maigo.music.core.designsystem.component.MaigoFavoritesTile
import party.maigo.music.core.designsystem.component.MaigoFilterChip
import party.maigo.music.core.designsystem.component.MaigoFilterChipRow
import party.maigo.music.core.designsystem.component.MaigoGreetingTitle
import party.maigo.music.core.designsystem.component.MaigoInlineError
import party.maigo.music.core.designsystem.component.MaigoQuickTile
import party.maigo.music.core.designsystem.component.MaigoSectionHeader
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

internal const val TILES_PER_ROW = 2
private const val TYPE_ERROR = "error"
private const val TYPE_CHIPS = "chips"
private const val TYPE_TILE_ROW = "tile-row"
internal const val TYPE_HEADER = "header"
private const val TYPE_ALBUM_ROW = "album-row"
private const val TYPE_ALBUM = "album"
private const val TYPE_EMPTY = "empty"

/**
 * The home: greeting title, then a pull-to-refresh list under it (error line, filter chips, tiles, album rows), then
 * the bottom bar with its only tab. Tiles, cards and chips do nothing yet: their screens are not built.
 */
@Composable
fun HomeScreen(state: HomeUiState, onAction: (HomeAction) -> Unit, modifier: Modifier = Modifier) {
    val sizes = MaigoTheme.sizes
    val greeting = stringResource(
        when (state.greeting) {
            HomeGreeting.Morning -> R.string.home_greeting_morning
            HomeGreeting.Afternoon -> R.string.home_greeting_afternoon
            HomeGreeting.Evening -> R.string.home_greeting_evening
        }
    )
    val tabLabel = stringResource(R.string.home_tab)
    val tabs = remember(tabLabel) {
        persistentListOf(MaigoBottomBarItem(tabLabel, MaigoIcons.House, selected = true))
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaigoTheme.colors.background)
            .statusBarsPadding()
    ) {
        MaigoGreetingTitle(
            // No « Bonjour » without the name: the empty title keeps the height, so the list does not jump.
            greeting = if (state.username.isEmpty()) "" else greeting,
            name = state.username,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = sizes.screenHorizontalPadding,
                    top = MaigoTheme.spacing.s12,
                    end = sizes.screenHorizontalPadding,
                    bottom = sizes.chipRowOuterPadding
                )
        )
        HomeBody(state = state, onAction = onAction, modifier = Modifier.weight(1f))
        MaigoBottomBar(items = tabs)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeBody(state: HomeUiState, onAction: (HomeAction) -> Unit, modifier: Modifier = Modifier) {
    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { onAction(HomeAction.Refresh) },
        modifier = modifier,
        state = pullState,
        indicator = {
            PullIndicator(
                state = pullState,
                isRefreshing = state.isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    ) {
        val refreshLabel = stringResource(R.string.home_action_refresh)
        val loadingLabel = stringResource(DesignR.string.maigo_loading)
        val loading = state.content == HomeUiContent.Loading
        LazyColumn(
            modifier = Modifier.fillMaxSize().semantics {
                // Pull is a gesture: screen readers get the same refresh as a custom action.
                customActions = listOf(
                    CustomAccessibilityAction(refreshLabel) {
                        onAction(HomeAction.Refresh)
                        true
                    }
                )
                if (loading) {
                    contentDescription = loadingLabel
                    liveRegion = LiveRegionMode.Polite
                }
            },
            contentPadding = PaddingValues(bottom = MaigoTheme.spacing.s16)
        ) {
            if (state.showRefreshError) {
                item(key = "error", contentType = TYPE_ERROR) {
                    MaigoInlineError(
                        text = stringResource(R.string.home_refresh_error),
                        actionLabel = stringResource(R.string.home_retry),
                        onAction = { onAction(HomeAction.Retry) },
                        onDismiss = { onAction(HomeAction.DismissError) },
                        modifier = Modifier
                            .padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding)
                            .testTag(HomeTags.REFRESH_ERROR)
                    )
                }
            }
            item(key = "chips", contentType = TYPE_CHIPS) { FilterChips() }
            when (val content = state.content) {
                HomeUiContent.Loading -> loadingItems()
                is HomeUiContent.Loaded -> loadedItems(content)
                HomeUiContent.ServerUnreachableEmpty -> item(key = "server-unreachable", contentType = TYPE_EMPTY) {
                    MaigoEmptyState(
                        icon = MaigoIcons.ServerOff,
                        title = stringResource(R.string.home_server_unreachable_title),
                        modifier = Modifier.padding(top = MaigoTheme.sizes.emptyStateTop).testTag(HomeTags.EMPTY_STATE),
                        body = stringResource(R.string.home_server_unreachable_body),
                        actionLabel = stringResource(R.string.home_retry),
                        onAction = { onAction(HomeAction.Retry) }
                    )
                }
                HomeUiContent.NoConnectionEmpty -> item(key = "offline", contentType = TYPE_EMPTY) {
                    MaigoEmptyState(
                        icon = MaigoIcons.WifiOff,
                        title = stringResource(R.string.home_offline_title),
                        modifier = Modifier.padding(top = MaigoTheme.sizes.emptyStateTop).testTag(HomeTags.EMPTY_STATE),
                        body = stringResource(R.string.home_offline_body),
                        actionLabel = stringResource(R.string.home_retry),
                        onAction = { onAction(HomeAction.Retry) }
                    )
                }
                HomeUiContent.LoadFailed -> item(key = "failed", contentType = TYPE_EMPTY) {
                    MaigoEmptyState(
                        icon = MaigoIcons.CircleAlert,
                        title = stringResource(R.string.home_load_failed),
                        modifier = Modifier.padding(top = MaigoTheme.sizes.emptyStateTop).testTag(HomeTags.EMPTY_STATE),
                        actionLabel = stringResource(R.string.home_retry),
                        onAction = { onAction(HomeAction.Retry) }
                    )
                }
                HomeUiContent.EmptyLibrary -> item(key = "empty", contentType = TYPE_EMPTY) {
                    MaigoEmptyState(
                        icon = MaigoIcons.Disc,
                        title = stringResource(R.string.home_empty_title),
                        modifier = Modifier.padding(top = MaigoTheme.sizes.emptyStateTop).testTag(HomeTags.EMPTY_STATE),
                        body = stringResource(R.string.home_empty_body)
                    )
                }
            }
        }
    }
}

/** The filter chips are visible and inert (no click action): « Tout » stays selected. */
@Composable
private fun FilterChips() {
    MaigoFilterChipRow(
        modifier = Modifier.padding(
            start = MaigoTheme.sizes.screenHorizontalPadding,
            end = MaigoTheme.sizes.screenHorizontalPadding,
            bottom = MaigoTheme.sizes.chipRowOuterPadding
        )
    ) {
        MaigoFilterChip(stringResource(R.string.home_filter_all), selected = true)
        MaigoFilterChip(stringResource(R.string.home_filter_albums), selected = false)
        MaigoFilterChip(stringResource(R.string.home_filter_playlists), selected = false)
        MaigoFilterChip(stringResource(R.string.home_filter_artists), selected = false)
    }
}

private fun LazyListScope.loadedItems(content: HomeUiContent.Loaded) {
    // Tiles sit two per list item (chunked by the mapper), keyed by their first tile.
    items(content.tileRows, key = { it.first().key }, contentType = { TYPE_TILE_ROW }) { row -> TileRow(row) }
    albumRow("recent", R.string.home_section_recent, content.recent)
    albumRow("frequent", R.string.home_section_frequent, content.frequent)
    albumRow("newest", R.string.home_section_newest, content.newest)
}

private fun LazyListScope.albumRow(id: String, title: Int, albums: ImmutableList<HomeAlbumUi>) {
    if (albums.isEmpty()) return
    item(key = "$id-header", contentType = TYPE_HEADER) {
        MaigoSectionHeader(
            title = stringResource(title),
            modifier = Modifier.padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding)
        )
    }
    item(key = "$id-row", contentType = TYPE_ALBUM_ROW) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = MaigoTheme.sizes.screenHorizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(MaigoTheme.sizes.albumRowGap)
        ) {
            items(albums, key = { it.key }, contentType = { TYPE_ALBUM }) { album -> AlbumCard(album) }
        }
    }
}

@Composable
private fun TileRow(tiles: ImmutableList<HomeTileUi>) {
    val gap = MaigoTheme.sizes.tileGap
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding)
            .padding(bottom = gap),
        horizontalArrangement = Arrangement.spacedBy(gap)
    ) {
        tiles.forEach { tile -> Tile(tile, Modifier.weight(1f)) }
        if (tiles.size < TILES_PER_ROW) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun Tile(tile: HomeTileUi, modifier: Modifier) {
    when (tile) {
        HomeTileUi.Favorites -> MaigoFavoritesTile(
            title = stringResource(R.string.home_tile_favorites),
            modifier = modifier.testTag(tile.key)
        )
        is HomeTileUi.Media -> MaigoQuickTile(title = tile.title, modifier = modifier.testTag(tile.key)) {
            MaigoCover(
                model = tile.cover,
                placeholder = tile.placeholder,
                shape = RectangleShape,
                size = MaigoTheme.sizes.tileHeight
            )
        }
    }
}

@Composable
private fun AlbumCard(album: HomeAlbumUi) {
    MaigoAlbumCard(title = album.title, subtitle = album.subtitle, modifier = Modifier.testTag(album.key)) {
        MaigoCover(
            model = album.cover,
            placeholder = album.placeholder,
            shape = RectangleShape,
            size = MaigoTheme.sizes.albumCover
        )
    }
}
