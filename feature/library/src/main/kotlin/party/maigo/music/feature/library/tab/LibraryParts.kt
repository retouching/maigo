package party.maigo.music.feature.library.tab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.core.designsystem.component.MaigoCover
import party.maigo.music.core.designsystem.component.MaigoFilterChip
import party.maigo.music.core.designsystem.component.MaigoFilterChipRow
import party.maigo.music.core.designsystem.component.MaigoListFooter
import party.maigo.music.core.designsystem.component.MaigoLoadingBar
import party.maigo.music.core.designsystem.component.MaigoQuickTile
import party.maigo.music.core.designsystem.component.MaigoSortMenu
import party.maigo.music.core.designsystem.component.MaigoToolIconPill
import party.maigo.music.core.designsystem.component.MaigoToolPill
import party.maigo.music.core.designsystem.component.rememberStartAnchoredLazyListState
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab
import party.maigo.music.feature.library.R
import party.maigo.music.feature.library.detail.DetailMenuSheet

@Composable
internal fun PinsRow(state: LibraryUiState, targets: LibraryTargets) {
    val sizes = MaigoTheme.sizes
    val listState = rememberStartAnchoredLazyListState(state.pins.firstOrNull()?.key)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(LibraryTags.PINS)
            .padding(top = MaigoTheme.spacing.s8, bottom = sizes.chipRowOuterPadding)
    ) {
        Text(
            text = stringResource(R.string.library_pinned),
            style = MaigoTheme.typography.groupLabel,
            color = MaigoTheme.colors.textSecondary,
            modifier = Modifier
                .padding(horizontal = sizes.screenHorizontalPadding)
                .padding(bottom = MaigoTheme.spacing.s8)
                .semantics { heading() }
        )
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = sizes.screenHorizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(sizes.tileGap)
        ) {
            items(items = state.pins, key = { it.key }, contentType = { TYPE_PINS }) { pin ->
                MaigoQuickTile(
                    title = pin.title,
                    modifier = Modifier.width(sizes.pinTileWidth).testTag(pin.key),
                    onClick = { targets.open(pin) },
                    onLongClick = { targets.menu(pin.menu) },
                    onLongClickLabel = targets.menuLabel
                ) {
                    MaigoCover(
                        model = pin.cover,
                        placeholder = pin.placeholder,
                        shape = RectangleShape,
                        size = sizes.tileHeight
                    )
                }
            }
        }
    }
}

@Composable
internal fun TabChips(selected: LibraryTab, onAction: (LibraryAction) -> Unit) {
    MaigoFilterChipRow(
        modifier = Modifier.padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding)
    ) {
        LibraryTab.entries.forEach { tab ->
            MaigoFilterChip(
                text = stringResource(tab.label()),
                selected = tab == selected,
                onClick = { onAction(LibraryAction.SelectTab(tab)) }
            )
        }
    }
}

internal fun LibraryTab.label(): Int = when (this) {
    LibraryTab.Albums -> R.string.library_tab_albums
    LibraryTab.Artists -> R.string.library_tab_artists
    LibraryTab.Playlists -> R.string.library_tab_playlists
    LibraryTab.Tracks -> R.string.library_tab_tracks
}

internal fun LibrarySort.label(): Int = when (this) {
    LibrarySort.AToZ -> R.string.library_sort_a_z
    LibrarySort.RecentlyAdded -> R.string.library_sort_recently_added
    LibrarySort.Year -> R.string.library_sort_year
}

/**
 * Filters (blue with their count when some are on), the sort (the active sort's name, its menu under it) and, for
 * the albums, the list / grid switch at the end. While [loadingBar] a 2dp bar slides under it. The toolbar is pulled
 * up by `chipToolbarOverlap` (its touch area overlaps the chips'), so its pills sit 16dp under the chips.
 */
@Composable
internal fun Toolbar(
    state: LibraryUiState,
    loadingBar: Boolean,
    onAction: (LibraryAction) -> Unit,
    onOpenFilters: () -> Unit
) {
    val sizes = MaigoTheme.sizes
    var sortOpen by rememberSaveable { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pullUp(sizes.chipToolbarOverlap)
            .testTag(LibraryTags.TOOLBAR)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = sizes.screenHorizontalPadding)
                .padding(bottom = sizes.chipRowOuterPadding),
            horizontalArrangement = Arrangement.spacedBy(sizes.chipGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.offersFilters) {
                val count = state.filters.activeCount
                MaigoToolPill(
                    label = stringResource(R.string.library_filters),
                    icon = MaigoIcons.Sliders,
                    active = count > 0,
                    onClick = onOpenFilters,
                    count = count.takeIf { it > 0 }
                )
            }
            Box {
                val sortLabel = stringResource(state.sort.label())
                val description = stringResource(R.string.library_sort_description, sortLabel)
                MaigoToolPill(
                    label = sortLabel,
                    icon = MaigoIcons.ArrowUpDown,
                    active = false,
                    onClick = { sortOpen = true },
                    modifier = Modifier.semantics { contentDescription = description }
                )
                if (sortOpen) {
                    val labels = state.sorts.map { stringResource(it.label()) }
                    MaigoSortMenu(
                        options = remember(labels) { labels.toImmutableList() },
                        selectedIndex = state.sorts.indexOf(state.sort),
                        onSelect = { onAction(LibraryAction.SelectSort(state.sorts[it])) },
                        onDismiss = { sortOpen = false }
                    )
                }
            }
            if (state.tab == LibraryTab.Albums) {
                Spacer(Modifier.weight(1f))
                MaigoToolIconPill(
                    icon = if (state.grid) MaigoIcons.List else MaigoIcons.LayoutGrid,
                    contentDescription = stringResource(
                        if (state.grid) R.string.library_show_as_list else R.string.library_show_as_grid
                    ),
                    active = false,
                    onClick = { onAction(LibraryAction.ToggleViewMode) }
                )
            }
        }
        if (loadingBar) {
            // Centered in the 16dp gap between the pills and the rows.
            MaigoLoadingBar(Modifier.align(Alignment.BottomStart).padding(bottom = sizes.chipRowOuterPadding))
        }
    }
}

@Composable
internal fun OfflineFooter(tab: LibraryTab, count: Int) {
    val plural = when (tab) {
        LibraryTab.Albums -> R.plurals.library_saved_albums
        LibraryTab.Artists -> R.plurals.library_saved_artists
        LibraryTab.Playlists -> R.plurals.library_saved_playlists
        LibraryTab.Tracks -> R.plurals.library_saved_tracks
    }
    MaigoListFooter(
        text = pluralStringResource(plural, count, count),
        modifier = Modifier.testTag(LibraryTags.FOOTER)
    )
}

@Composable
internal fun LibraryMenu(menu: LibraryMenuUi, targets: LibraryTargets) {
    val subtitle = when (val line = menu.subtitle) {
        is LibraryMenuSubtitle.Text -> line.value
        is LibraryMenuSubtitle.Albums -> pluralStringResource(R.plurals.library_albums, line.count, line.count)
        is LibraryMenuSubtitle.Tracks -> {
            val tracks = pluralStringResource(R.plurals.library_tracks, line.count, line.count)
            listOfNotNull(line.owner, tracks).joinToString(", ")
        }
        LibraryMenuSubtitle.ArtistLabel -> stringResource(R.string.library_menu_artist)
        LibraryMenuSubtitle.PlaylistLabel -> stringResource(R.string.library_menu_playlist)
    }
    DetailMenuSheet(
        menu = menu.menu,
        onFavorite = { targets.onAction(LibraryAction.MenuToggleFavorite) },
        onPin = { targets.onAction(LibraryAction.MenuTogglePin) },
        // The sheet calls onDismiss (CloseMenu) right after a « go to » entry, so the menu is closed once.
        onGoToAlbum = targets.onOpenAlbum,
        onGoToArtist = targets.onOpenArtist,
        onDismiss = { targets.onAction(LibraryAction.CloseMenu) },
        subtitle = subtitle
    )
}

/** Lays the content out [by] higher and that much shorter: what follows keeps its gap to the content's bottom. */
private fun Modifier.pullUp(by: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val shift = by.roundToPx()
    layout(placeable.width, (placeable.height - shift).coerceAtLeast(0)) { placeable.place(0, -shift) }
}
