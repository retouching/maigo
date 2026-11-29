package party.maigo.music.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import party.maigo.music.core.designsystem.component.MaigoFavoritesTile
import party.maigo.music.core.designsystem.component.MaigoSkeleton
import party.maigo.music.core.designsystem.theme.MaigoTheme

private const val SKELETON_ROWS = 4
private const val SKELETON_TEXT_WIDTH = 0.55f
private const val TYPE_SKELETON_TILE_ROW = "skeleton-tile-row"

/**
 * First load: the favorites tile is real (it opens the favorites without waiting for the server), the seven other
 * tiles of the grid are shimmering skeletons with the cover square and a line of text.
 */
internal fun LazyListScope.loadingItems(targets: HomeTargets) {
    items(
        count = SKELETON_ROWS,
        key = { "skeleton-tile-row-$it" },
        contentType = { TYPE_SKELETON_TILE_ROW }
    ) { index ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding)
                .padding(bottom = MaigoTheme.sizes.tileGap),
            horizontalArrangement = Arrangement.spacedBy(MaigoTheme.sizes.tileGap)
        ) {
            if (index == 0) {
                MaigoFavoritesTile(
                    title = stringResource(R.string.home_tile_favorites),
                    modifier = Modifier.weight(1f).testTag(HomeTileUi.Favorites.key),
                    onClick = targets.onOpenFavorites
                )
                SkeletonTile(Modifier.weight(1f))
            } else {
                repeat(TILES_PER_ROW) { SkeletonTile(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SkeletonTile(modifier: Modifier) {
    val sizes = MaigoTheme.sizes
    Row(
        modifier = modifier
            .height(sizes.tileHeight)
            .clip(MaigoTheme.shapes.tile)
            .background(MaigoTheme.colors.surface)
            .testTag(HomeTags.SKELETON_TILE),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MaigoSkeleton(modifier = Modifier.size(sizes.tileHeight))
        MaigoSkeleton(
            modifier = Modifier
                .padding(horizontal = sizes.tileTextPadding)
                .fillMaxWidth(SKELETON_TEXT_WIDTH)
                .height(sizes.skeletonTextHeight),
            shape = MaigoTheme.shapes.tile
        )
    }
}
