package party.maigo.music.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import party.maigo.music.core.designsystem.component.MaigoSectionHeader
import party.maigo.music.core.designsystem.component.MaigoSkeleton
import party.maigo.music.core.designsystem.theme.MaigoTheme

private const val SKELETON_TILES = 8
private const val SKELETON_CARDS = 3
private const val SKELETON_TEXT_WIDTH = 0.7f
private const val SKELETON_SUBTITLE_WIDTH = 0.45f
private const val TYPE_SKELETON_TILE_ROW = "skeleton-tile-row"
private const val TYPE_SKELETON_ROW = "skeleton-row"

/** First load: shimmering blocks stand for the tiles and for the first two rows. */
internal fun LazyListScope.loadingItems() {
    items(
        count = SKELETON_TILES / TILES_PER_ROW,
        key = { "skeleton-tile-row-$it" },
        contentType = { TYPE_SKELETON_TILE_ROW }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding)
                .padding(bottom = MaigoTheme.sizes.tileGap),
            horizontalArrangement = Arrangement.spacedBy(MaigoTheme.sizes.tileGap)
        ) {
            repeat(TILES_PER_ROW) {
                MaigoSkeleton(
                    modifier = Modifier
                        .weight(1f)
                        .height(MaigoTheme.sizes.tileHeight)
                        .testTag(HomeTags.SKELETON_TILE),
                    shape = MaigoTheme.shapes.tile
                )
            }
        }
    }
    skeletonRow("recent", R.string.home_section_recent)
    skeletonRow("frequent", R.string.home_section_frequent)
}

private fun LazyListScope.skeletonRow(id: String, title: Int) {
    item(key = "$id-header", contentType = TYPE_HEADER) {
        MaigoSectionHeader(
            title = stringResource(title),
            modifier = Modifier.padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding)
        )
    }
    item(key = "$id-row", contentType = TYPE_SKELETON_ROW) {
        Row(
            modifier = Modifier.padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(MaigoTheme.sizes.albumRowGap)
        ) {
            repeat(SKELETON_CARDS) { SkeletonCard() }
        }
    }
}

@Composable
private fun SkeletonCard() {
    val sizes = MaigoTheme.sizes
    Column(
        modifier = Modifier.testTag(HomeTags.SKELETON_CARD),
        verticalArrangement = Arrangement.spacedBy(sizes.albumTextGap)
    ) {
        MaigoSkeleton(modifier = Modifier.size(sizes.albumCover), shape = MaigoTheme.shapes.line)
        MaigoSkeleton(
            modifier = Modifier
                .fillMaxWidth(SKELETON_TEXT_WIDTH)
                .height(sizes.skeletonTextHeight),
            shape = MaigoTheme.shapes.tile
        )
        MaigoSkeleton(
            modifier = Modifier
                .fillMaxWidth(SKELETON_SUBTITLE_WIDTH)
                .height(sizes.skeletonTextHeight),
            shape = MaigoTheme.shapes.tile
        )
    }
}
