package party.maigo.music.feature.library.tab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import party.maigo.music.core.designsystem.component.MaigoCover
import party.maigo.music.core.designsystem.component.MaigoEmptyState
import party.maigo.music.core.designsystem.component.MaigoGridCard
import party.maigo.music.core.designsystem.component.MaigoListRow
import party.maigo.music.core.designsystem.component.MaigoSkeleton
import party.maigo.music.core.designsystem.component.MaigoTrackRow
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoSizes
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.library.LibraryTab
import party.maigo.music.feature.library.R

private const val SKELETON_ITEMS = 6
private const val SKELETON_TITLE_WIDTH = 0.8f
private const val SKELETON_SUBTITLE_WIDTH = 0.5f
private const val TYPE_SKELETON_CARD = "skeleton-card"
private const val TYPE_SKELETON_ROW = "skeleton-row"

/**
 * Horizontal padding of a grid cell in [column] (0 or 1): the screen margin outside, half the 12dp column gap
 * inside, so both covers have the same width and the grid lines up with the rest of the screen.
 */
private fun Modifier.cellPadding(column: Int, sizes: MaigoSizes): Modifier {
    val half = sizes.gridColumnGap / 2
    val outer = sizes.screenHorizontalPadding
    return padding(
        start = if (column == 0) outer else half,
        end = if (column == 0) half else outer,
        bottom = sizes.gridRowGap
    )
}

/** One paged row: a grid card for the albums in grid view, else a list row (a track row for the tracks). */
@Composable
internal fun LibraryRow(row: LibraryRowUi, grid: Boolean, column: Int, targets: LibraryTargets) {
    val sizes = MaigoTheme.sizes
    val listShape = MaigoTheme.shapes.tile
    when (row) {
        is LibraryRowUi.Album -> if (grid) {
            MaigoGridCard(
                title = row.title,
                subtitle = row.artist,
                cover = { size -> MaigoCover(row.cover, row.placeholder, MaigoTheme.shapes.line, size) },
                modifier = Modifier.cellPadding(column, sizes),
                onClick = { targets.open(row) },
                onLongClick = { targets.menu(row.menu) },
                onLongClickLabel = targets.menuLabel
            )
        } else {
            MaigoListRow(
                title = row.title,
                subtitle = row.listSubtitle.ifEmpty { null },
                cover = { MaigoCover(row.cover, row.placeholder, listShape, sizes.listCover) },
                modifier = Modifier.fillMaxWidth(),
                onClick = { targets.open(row) },
                onMoreClick = { targets.menu(row.menu) },
                onLongClick = { targets.menu(row.menu) },
                onLongClickLabel = targets.menuLabel
            )
        }
        is LibraryRowUi.Artist -> MaigoListRow(
            title = row.name,
            subtitle = pluralStringResource(R.plurals.library_albums, row.albumCount, row.albumCount),
            cover = { MaigoCover(row.cover, row.placeholder, CircleShape, sizes.listCover) },
            modifier = Modifier.fillMaxWidth(),
            onClick = { targets.open(row) },
            onMoreClick = { targets.menu(row.menu) },
            onLongClick = { targets.menu(row.menu) },
            onLongClickLabel = targets.menuLabel
        )
        is LibraryRowUi.Playlist -> {
            val tracks = pluralStringResource(R.plurals.library_tracks, row.songCount, row.songCount)
            MaigoListRow(
                title = row.name,
                subtitle = listOfNotNull(tracks, row.owner).joinToString(", "),
                cover = { MaigoCover(row.cover, row.placeholder, listShape, sizes.listCover) },
                modifier = Modifier.fillMaxWidth(),
                onClick = { targets.open(row) },
                onMoreClick = { targets.menu(row.menu) },
                onLongClick = { targets.menu(row.menu) },
                onLongClickLabel = targets.menuLabel
            )
        }
        is LibraryRowUi.Track -> MaigoTrackRow(
            title = row.title,
            artists = row.artists,
            durationText = row.durationText,
            onMoreClick = { targets.menu(row.menu) },
            modifier = Modifier.fillMaxWidth(),
            leadingCover = { MaigoCover(row.cover, row.placeholder, listShape, sizes.trackCover) },
            favoriteState = row.favorite,
            onLongClick = { targets.menu(row.menu) },
            onLongClickLabel = targets.menuLabel
        )
    }
}

/** First load: six shimmering cards (grid) or rows (list), the toolbar above stays usable. */
internal fun LazyGridScope.skeletonItems(grid: Boolean) {
    items(
        count = SKELETON_ITEMS,
        key = { "skeleton-$it" },
        span = { GridItemSpan(if (grid) 1 else maxLineSpan) },
        contentType = { if (grid) TYPE_SKELETON_CARD else TYPE_SKELETON_ROW }
    ) { index ->
        if (grid) SkeletonCard(index % 2) else SkeletonRow()
    }
}

@Composable
private fun SkeletonCard(column: Int) {
    val sizes = MaigoTheme.sizes
    Column(modifier = Modifier.cellPadding(column, sizes).testTag(LibraryTags.SKELETON)) {
        BoxWithConstraints {
            MaigoSkeleton(modifier = Modifier.size(maxWidth), shape = MaigoTheme.shapes.line)
        }
        SkeletonText(SKELETON_TITLE_WIDTH, Modifier.padding(top = sizes.gridTitleGap))
        SkeletonText(SKELETON_SUBTITLE_WIDTH, Modifier.padding(top = MaigoTheme.spacing.s4))
    }
}

@Composable
private fun SkeletonRow() {
    val sizes = MaigoTheme.sizes
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.listMinHeight)
            .padding(horizontal = sizes.screenHorizontalPadding)
            .testTag(LibraryTags.SKELETON),
        horizontalArrangement = Arrangement.spacedBy(sizes.trackGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MaigoSkeleton(modifier = Modifier.size(sizes.listCover), shape = MaigoTheme.shapes.tile)
        Column(modifier = Modifier.weight(1f)) {
            SkeletonText(SKELETON_TITLE_WIDTH)
            SkeletonText(SKELETON_SUBTITLE_WIDTH, Modifier.padding(top = MaigoTheme.spacing.s4))
        }
    }
}

@Composable
private fun SkeletonText(width: Float, modifier: Modifier = Modifier) {
    MaigoSkeleton(
        modifier = modifier
            .fillMaxWidth(width)
            .height(MaigoTheme.sizes.skeletonTextHeight),
        shape = MaigoTheme.shapes.tile
    )
}

/**
 * The states without rows: « Empty library » (no action), « No connection » and « Server unreachable » (both with
 * « Retry », which retries the list), « Loading failed », « No albums » (and artists, playlists, tracks: a title
 * only) and « No results » with « Clear filters ».
 */
@Composable
internal fun LibraryEmptyState(
    body: LibraryBody,
    tab: LibraryTab,
    onAction: (LibraryAction) -> Unit,
    onRetry: () -> Unit
) {
    val modifier = Modifier
        .padding(top = MaigoTheme.sizes.emptyStateTop)
        .testTag(LibraryTags.EMPTY_STATE)
    val retry = stringResource(R.string.library_retry)
    when (body) {
        LibraryBody.EmptyLibrary -> MaigoEmptyState(
            icon = MaigoIcons.Disc,
            title = stringResource(R.string.library_empty_title),
            modifier = modifier,
            body = stringResource(R.string.library_empty_body)
        )
        LibraryBody.NoConnectionEmpty -> MaigoEmptyState(
            icon = MaigoIcons.WifiOff,
            title = stringResource(R.string.library_offline_title),
            modifier = modifier,
            body = stringResource(R.string.library_tab_offline_body),
            actionLabel = retry,
            onAction = onRetry
        )
        LibraryBody.ServerUnreachableEmpty -> MaigoEmptyState(
            icon = MaigoIcons.ServerOff,
            title = stringResource(R.string.library_server_unreachable_title),
            modifier = modifier,
            body = stringResource(R.string.library_tab_server_unreachable_body),
            actionLabel = retry,
            onAction = onRetry
        )
        LibraryBody.LoadFailed -> MaigoEmptyState(
            icon = MaigoIcons.CircleAlert,
            title = stringResource(R.string.library_load_failed),
            modifier = modifier,
            actionLabel = retry,
            onAction = onRetry
        )
        LibraryBody.EmptyTab -> EmptyTabState(tab, modifier)
        LibraryBody.NoResults -> MaigoEmptyState(
            icon = MaigoIcons.Sliders,
            title = stringResource(R.string.library_no_results),
            modifier = modifier,
            actionLabel = stringResource(R.string.library_clear_filters),
            onAction = { onAction(LibraryAction.ClearFilters) }
        )
        LibraryBody.Loading, LibraryBody.Items, LibraryBody.EmptyList -> Unit
    }
}

/** « No albums », « No artists », « No playlists », « No tracks »: a title only, no sentence and no action. */
@Composable
private fun EmptyTabState(tab: LibraryTab, modifier: Modifier) {
    val (icon, title) = when (tab) {
        LibraryTab.Albums -> MaigoIcons.Disc to R.string.library_no_albums
        LibraryTab.Artists -> MaigoIcons.User to R.string.library_no_artists
        LibraryTab.Playlists -> MaigoIcons.Library to R.string.library_no_playlists
        LibraryTab.Tracks -> MaigoIcons.Music to R.string.library_no_tracks
    }
    MaigoEmptyState(icon = icon, title = stringResource(title), modifier = modifier)
}
