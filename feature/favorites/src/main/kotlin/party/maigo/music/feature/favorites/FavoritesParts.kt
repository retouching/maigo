package party.maigo.music.feature.favorites

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.core.designsystem.component.MaigoActionRow
import party.maigo.music.core.designsystem.component.MaigoEmptyState
import party.maigo.music.core.designsystem.component.MaigoFilterChip
import party.maigo.music.core.designsystem.component.MaigoFilterChipRow
import party.maigo.music.core.designsystem.component.MaigoItemMenuCallbacks
import party.maigo.music.core.designsystem.component.MaigoItemMenuSheet
import party.maigo.music.core.designsystem.component.MaigoLoadingBar
import party.maigo.music.core.designsystem.component.MaigoSortMenu
import party.maigo.music.core.designsystem.component.MaigoToolIconPill
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.favorites.FavoritesSort
import party.maigo.music.core.model.library.MenuTarget

private const val MILLIS_PER_MINUTE = 60_000L
private const val HALF_MINUTE_MILLIS = 30_000L
private const val MINUTES_PER_HOUR = 60L

/** The chips and, at their end, the sort button (blue while another order than the default is on). */
@Composable
internal fun FavoritesChips(state: FavoritesUiState, onAction: (FavoritesAction) -> Unit) {
    val sizes = MaigoTheme.sizes
    var sortOpen by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = sizes.screenHorizontalPadding)
            .testTag(FavoritesTags.CHIPS),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MaigoFilterChipRow {
            FavoritesTab.entries.forEach { tab ->
                MaigoFilterChip(
                    text = stringResource(tab.label()),
                    selected = tab == state.tab,
                    onClick = { onAction(FavoritesAction.SelectTab(tab)) }
                )
            }
        }
        Box(modifier = Modifier.weight(1f))
        Box {
            val sortLabel = stringResource(state.sort.label())
            MaigoToolIconPill(
                icon = MaigoIcons.ArrowUpDown,
                contentDescription = stringResource(R.string.favorites_sort_description, sortLabel),
                active = state.sort != FavoritesSort.Default,
                onClick = { sortOpen = true },
                modifier = Modifier.testTag(FavoritesTags.SORT)
            )
            if (sortOpen) {
                val labels = FavoritesSort.entries.map { stringResource(it.label()) }
                MaigoSortMenu(
                    options = remember(labels) { labels.toImmutableList() },
                    selectedIndex = state.sort.ordinal,
                    onSelect = { onAction(FavoritesAction.SelectSort(FavoritesSort.entries[it])) },
                    onDismiss = { sortOpen = false }
                )
            }
        }
    }
}

private fun FavoritesTab.label(): Int = when (this) {
    FavoritesTab.Tracks -> R.string.favorites_tab_tracks
    FavoritesTab.Albums -> R.string.favorites_tab_albums
    FavoritesTab.Artists -> R.string.favorites_tab_artists
}

private fun FavoritesSort.label(): Int = when (this) {
    FavoritesSort.RecentlyAdded -> R.string.favorites_sort_recently_added
    FavoritesSort.AToZ -> R.string.favorites_sort_a_z
}

/**
 * The action row under the chips, the one of an album page without heart and « … »: download (disabled until
 * downloads exist), then « 6 tracks, 24 min » / « 4 albums, 3 h 12 min » / « 3 artists », then shuffle and play
 * (disabled until playback exists).
 */
@Composable
internal fun FavoritesActionRow(meta: FavoritesMetaUi, tab: FavoritesTab) {
    val count = when (tab) {
        FavoritesTab.Tracks -> pluralStringResource(R.plurals.favorites_tracks, meta.count, meta.count)
        FavoritesTab.Albums -> pluralStringResource(R.plurals.favorites_albums, meta.count, meta.count)
        FavoritesTab.Artists -> pluralStringResource(R.plurals.favorites_artists, meta.count, meta.count)
    }
    val length = if (tab == FavoritesTab.Artists) null else lengthText(meta.durationMs)
    MaigoActionRow(
        onShuffleClick = {},
        onPlayClick = {},
        modifier = Modifier
            .padding(top = MaigoTheme.sizes.actionRowTop, bottom = MaigoTheme.sizes.actionRowBottom)
            .testTag(FavoritesTags.ACTIONS),
        downloadEnabled = false,
        meta = listOfNotNull(count, length).joinToString(", "),
        playEnabled = false
    )
}

/** A length rounded to the nearest minute, « 24 min » or « 3 h 12 min ». */
@Composable
private fun lengthText(durationMs: Long): String {
    val minutes = (durationMs.coerceAtLeast(0L) + HALF_MINUTE_MILLIS) / MILLIS_PER_MINUTE
    val hours = (minutes / MINUTES_PER_HOUR).toInt()
    val rest = (minutes % MINUTES_PER_HOUR).toInt()
    return if (hours > 0) {
        stringResource(R.string.favorites_duration_hours, hours, rest)
    } else {
        stringResource(R.string.favorites_duration_minutes, rest)
    }
}

@Composable
internal fun LoadingRow() {
    MaigoLoadingBar(Modifier.testTag(FavoritesTags.LOADING))
}

/**
 * The states without rows: « No favorites » with a sentence for the chip, « No connection » and « Server
 * unreachable » (with « Retry »), « Loading failed ».
 */
@Composable
internal fun FavoritesEmptyState(content: FavoritesContent, tab: FavoritesTab, onAction: (FavoritesAction) -> Unit) {
    val modifier = Modifier
        .padding(top = MaigoTheme.sizes.emptyStateTop)
        .testTag(FavoritesTags.EMPTY_STATE)
    val retry = stringResource(R.string.favorites_retry)
    val onRetry = { onAction(FavoritesAction.Retry) }
    when (content) {
        FavoritesContent.NoConnectionEmpty -> MaigoEmptyState(
            icon = MaigoIcons.WifiOff,
            title = stringResource(R.string.favorites_offline_title),
            modifier = modifier,
            body = stringResource(R.string.favorites_offline_body),
            actionLabel = retry,
            onAction = onRetry
        )
        FavoritesContent.ServerUnreachableEmpty -> MaigoEmptyState(
            icon = MaigoIcons.ServerOff,
            title = stringResource(R.string.favorites_server_unreachable_title),
            modifier = modifier,
            body = stringResource(R.string.favorites_server_unreachable_body),
            actionLabel = retry,
            onAction = onRetry
        )
        FavoritesContent.LoadFailed -> MaigoEmptyState(
            icon = MaigoIcons.CircleAlert,
            title = stringResource(R.string.favorites_load_failed),
            modifier = modifier,
            actionLabel = retry,
            onAction = onRetry
        )
        else -> MaigoEmptyState(
            icon = MaigoIcons.Heart,
            title = stringResource(R.string.favorites_empty_title),
            modifier = modifier,
            body = stringResource(tab.emptyBody())
        )
    }
}

private fun FavoritesTab.emptyBody(): Int = when (this) {
    FavoritesTab.Tracks -> R.string.favorites_empty_tracks
    FavoritesTab.Albums -> R.string.favorites_empty_albums
    FavoritesTab.Artists -> R.string.favorites_empty_artists
}

@Composable
internal fun FavoritesMenuSheet(menu: FavoritesMenuUi, targets: FavoritesTargets) {
    val artistLabel = stringResource(R.string.favorites_artist)
    val callbacks = remember(targets) {
        MaigoItemMenuCallbacks(
            onFavorite = { targets.onAction(FavoritesAction.MenuToggleFavorite) },
            onPin = { targets.onAction(FavoritesAction.MenuTogglePin) },
            // The sheet calls onDismiss (CloseMenu) right after a « go to » entry, so the menu is closed once.
            onGoToAlbum = targets.onOpenAlbum,
            onGoToArtist = targets.onOpenArtist,
            onDismiss = { targets.onAction(FavoritesAction.CloseMenu) }
        )
    }
    MaigoItemMenuSheet(
        target = menu.target,
        subtitle = if (menu.target is MenuTarget.Artist) artistLabel else menu.subtitle,
        artists = menu.artists,
        callbacks = callbacks
    )
}
