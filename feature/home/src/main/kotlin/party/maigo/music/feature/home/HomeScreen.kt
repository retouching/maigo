package party.maigo.music.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import party.maigo.music.core.designsystem.R as DesignR
import party.maigo.music.core.designsystem.component.MaigoEmptyState
import party.maigo.music.core.designsystem.component.MaigoFilterChip
import party.maigo.music.core.designsystem.component.MaigoFilterChipRow
import party.maigo.music.core.designsystem.component.MaigoGreetingTitle
import party.maigo.music.core.designsystem.component.MaigoIconButton
import party.maigo.music.core.designsystem.component.MaigoItemMenuCallbacks
import party.maigo.music.core.designsystem.component.MaigoItemMenuSheet
import party.maigo.music.core.designsystem.component.MaigoNotificationHost
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.LocalAnimationsEnabled
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.library.Decade
import party.maigo.music.core.model.library.MenuTarget

internal const val TILES_PER_ROW = 2
private const val TYPE_CHIPS = "chips"
internal const val TYPE_HEADER = "header"
private const val TYPE_EMPTY = "empty"

/** The 48dp gear box overhangs the screen padding by 13dp, so its 22dp icon ends on the content edge. */
private val GEAR_OVERHANG = 13.dp

/** What a tap or a long press on the home does. Stable: the lambdas come from the caller of the screen. */
@Immutable
@Suppress("LongParameterList")
internal class HomeTargets(
    val onAction: (HomeAction) -> Unit,
    val onOpenFavorites: () -> Unit,
    val onOpenAlbum: (String) -> Unit,
    val onOpenArtist: (String) -> Unit,
    val onOpenPlaylist: (String) -> Unit,
    val onOpenLibrary: (String?, Decade?) -> Unit,
    val onRandom: () -> Unit,
    val menuLabel: String
) {
    fun open(menu: MenuTarget) = when (menu) {
        is MenuTarget.Album -> onOpenAlbum(menu.id)
        is MenuTarget.Artist -> onOpenArtist(menu.id)
        is MenuTarget.Playlist -> onOpenPlaylist(menu.id)
        is MenuTarget.Track -> Unit
    }

    fun longPress(menu: MenuTarget) = onAction(HomeAction.OpenMenu(menu))
}

/**
 * The home: the greeting title with the settings gear at its end, then a pull-to-refresh list under it (filter
 * chips, tiles, sections), the refresh error as a notification over the top, and the item menu in a bottom sheet.
 * The bottom bar belongs to the shell around the screen. Every tile and card opens its page through the callbacks;
 * a long press opens the menu of an album, an artist or a playlist. « Au hasard » of a new account scrolls to the
 * random section.
 */
@Suppress("LongParameterList")
@Composable
fun HomeScreen(
    state: HomeUiState,
    onAction: (HomeAction) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenLibrary: (genre: String?, decade: Decade?) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val animated by rememberUpdatedState(LocalAnimationsEnabled.current)
    val content by rememberUpdatedState(state.content)
    val menuLabel = stringResource(DesignR.string.maigo_more_actions)
    val targets = remember(
        onAction,
        onOpenFavorites,
        onOpenAlbum,
        onOpenArtist,
        onOpenPlaylist,
        onOpenLibrary,
        menuLabel
    ) {
        HomeTargets(
            onAction = onAction,
            onOpenFavorites = onOpenFavorites,
            onOpenAlbum = onOpenAlbum,
            onOpenArtist = onOpenArtist,
            onOpenPlaylist = onOpenPlaylist,
            onOpenLibrary = onOpenLibrary,
            onRandom = {
                val randomIndex = (content as? HomeUiContent.Loaded)?.randomHeaderIndex() ?: 0
                scope.launch {
                    if (animated) listState.animateScrollToItem(randomIndex) else listState.scrollToItem(randomIndex)
                }
            },
            menuLabel = menuLabel
        )
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaigoTheme.colors.background)
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            HomeTopRow(state = state, onOpenSettings = onOpenSettings)
            HomeBody(state = state, targets = targets, listState = listState, modifier = Modifier.weight(1f))
        }
        MaigoNotificationHost(
            visible = state.showRefreshError,
            text = stringResource(R.string.home_refresh_error),
            actionLabel = stringResource(R.string.home_retry),
            onAction = { onAction(HomeAction.Retry) },
            onDismiss = { onAction(HomeAction.DismissError) },
            modifier = Modifier
                .statusBarsPadding()
                .then(if (state.showRefreshError) Modifier.testTag(HomeTags.REFRESH_ERROR) else Modifier)
        )
        state.menu?.let { menu -> HomeMenu(menu = menu, targets = targets) }
    }
}

/**
 * Position of the random section header in the list: the chips, the tile rows, then two items (header and row) for
 * each of the recent, most played and new albums sections that is not empty.
 */
private fun HomeUiContent.Loaded.randomHeaderIndex(): Int {
    val before = listOf(recent, frequent, newest).count { it.isNotEmpty() }
    return 1 + tileRows.size + before * 2
}

@Composable
private fun HomeTopRow(state: HomeUiState, onOpenSettings: () -> Unit) {
    val sizes = MaigoTheme.sizes
    val greeting = stringResource(
        when (state.greeting) {
            HomeGreeting.Morning -> R.string.home_greeting_morning
            HomeGreeting.Afternoon -> R.string.home_greeting_afternoon
            HomeGreeting.Evening -> R.string.home_greeting_evening
        }
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = sizes.screenHorizontalPadding, end = sizes.screenHorizontalPadding - GEAR_OVERHANG),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MaigoGreetingTitle(
            // No « Bonjour » without the name: the empty title keeps the height, so the list does not jump.
            greeting = if (state.username.isEmpty()) "" else greeting,
            name = state.username,
            modifier = Modifier.weight(1f)
        )
        MaigoIconButton(
            imageVector = MaigoIcons.Settings,
            contentDescription = stringResource(R.string.home_settings),
            onClick = onOpenSettings,
            iconSize = sizes.topBarIcon
        )
    }
}

@Composable
private fun HomeMenu(menu: HomeMenuUi, targets: HomeTargets) {
    val target = menu.target
    val subtitle = when (target) {
        is MenuTarget.Album -> target.artist
        is MenuTarget.Artist -> stringResource(R.string.home_menu_artist)
        is MenuTarget.Playlist -> stringResource(R.string.home_menu_playlist)
        is MenuTarget.Track -> ""
    }
    val callbacks = remember(targets) {
        MaigoItemMenuCallbacks(
            onFavorite = { targets.onAction(HomeAction.ToggleFavorite) },
            onPin = { targets.onAction(HomeAction.TogglePin) },
            // The sheet calls onDismiss (CloseMenu) right after a « go to » entry, so the menu is closed once.
            onGoToAlbum = targets.onOpenAlbum,
            onGoToArtist = targets.onOpenArtist,
            onDismiss = { targets.onAction(HomeAction.CloseMenu) }
        )
    }
    MaigoItemMenuSheet(
        target = target,
        subtitle = subtitle,
        artists = persistentListOf(),
        callbacks = callbacks
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeBody(
    state: HomeUiState,
    targets: HomeTargets,
    listState: LazyListState,
    modifier: Modifier = Modifier
) {
    val onAction = targets.onAction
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
            state = listState,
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
            item(key = "chips", contentType = TYPE_CHIPS) { FilterChips(state.filter, onAction) }
            when (val content = state.content) {
                HomeUiContent.Loading -> loadingItems()
                is HomeUiContent.Loaded -> loadedItems(content, targets)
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

/** The chips filter the sections; the selected one follows [filter]. */
@Composable
private fun FilterChips(filter: HomeFilter, onAction: (HomeAction) -> Unit) {
    MaigoFilterChipRow(
        modifier = Modifier.padding(
            start = MaigoTheme.sizes.screenHorizontalPadding,
            end = MaigoTheme.sizes.screenHorizontalPadding,
            bottom = MaigoTheme.sizes.chipRowOuterPadding
        )
    ) {
        Chip(R.string.home_filter_all, HomeFilter.All, filter, onAction)
        Chip(R.string.home_filter_albums, HomeFilter.Albums, filter, onAction)
        Chip(R.string.home_filter_playlists, HomeFilter.Playlists, filter, onAction)
        Chip(R.string.home_filter_artists, HomeFilter.Artists, filter, onAction)
    }
}

@Composable
private fun Chip(label: Int, value: HomeFilter, selected: HomeFilter, onAction: (HomeAction) -> Unit) {
    MaigoFilterChip(
        text = stringResource(label),
        selected = value == selected,
        onClick = { onAction(HomeAction.SelectFilter(value)) }
    )
}
