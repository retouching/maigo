package party.maigo.music.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.ImmutableList
import party.maigo.music.core.designsystem.component.MaigoCover
import party.maigo.music.core.designsystem.component.MaigoFavoritesTile
import party.maigo.music.core.designsystem.component.MaigoQuickTile
import party.maigo.music.core.designsystem.theme.MaigoTheme

/** The two-column grid of the home: the favorites tile, then the quick picks. */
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
        // A tap does nothing before the player exists; the long press opens the menu of the track.
        is HomeTileUi.Track -> MaigoQuickTile(
            title = tile.title,
            modifier = tagged,
            subtitle = tile.subtitle,
            onLongClick = { targets.longPress(tile.menu, tile.subtitle.orEmpty(), tile.menuArtists) },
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
