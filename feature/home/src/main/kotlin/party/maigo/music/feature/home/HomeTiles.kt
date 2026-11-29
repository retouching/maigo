package party.maigo.music.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.ImmutableList
import party.maigo.music.core.designsystem.component.MaigoCover
import party.maigo.music.core.designsystem.component.MaigoFavoritesTile
import party.maigo.music.core.designsystem.component.MaigoQuickTile
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.CoverPlaceholder
import party.maigo.music.core.designsystem.theme.MaigoTheme

/** The two-column grid of the home: quick access, or the category tiles of a new account. */
@Composable
internal fun TileRow(tiles: ImmutableList<HomeTileUi>, targets: HomeTargets) {
    val gap = MaigoTheme.sizes.tileGap
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding)
            .padding(bottom = gap),
        horizontalArrangement = Arrangement.spacedBy(gap)
    ) {
        tiles.forEach { tile -> Tile(tile, targets, Modifier.weight(1f)) }
        if (tiles.size < TILES_PER_ROW) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun Tile(tile: HomeTileUi, targets: HomeTargets, modifier: Modifier) {
    val tagged = modifier.testTag(tile.key)
    when (tile) {
        HomeTileUi.Favorites -> MaigoFavoritesTile(
            title = stringResource(R.string.home_tile_favorites),
            modifier = tagged,
            onClick = targets.onOpenFavorites
        )
        HomeTileUi.Random -> MaigoFavoritesTile(
            title = stringResource(R.string.home_section_random),
            modifier = tagged,
            icon = MaigoIcons.Shuffle,
            onClick = targets.onRandom
        )
        is HomeTileUi.Genre -> MaigoQuickTile(
            title = tile.name,
            modifier = tagged,
            onClick = { targets.onOpenLibrary(tile.name, null) }
        ) { GenreCover(tile.placeholder) }
        is HomeTileUi.Media -> MaigoQuickTile(
            title = tile.title,
            modifier = tagged,
            onClick = { targets.open(tile.menu) },
            onLongClick = { targets.longPress(tile.menu) },
            onLongClickLabel = targets.menuLabel
        ) {
            MaigoCover(
                model = tile.cover,
                placeholder = tile.placeholder,
                shape = RectangleShape,
                size = MaigoTheme.sizes.tileHeight
            )
        }
    }
}

/** The square of a genre tile: the stable gradient of the genre with a note. */
@Composable
private fun GenreCover(placeholder: CoverPlaceholder) {
    val gradient = remember(placeholder) { Brush.linearGradient(listOf(placeholder.start, placeholder.end)) }
    Box(
        modifier = Modifier.size(MaigoTheme.sizes.tileHeight).background(gradient),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = MaigoIcons.Music,
            contentDescription = null,
            modifier = Modifier.size(MaigoTheme.sizes.tileGenreIcon),
            tint = MaigoTheme.colors.text
        )
    }
}
