package party.maigo.music.feature.favorites

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.Dp
import party.maigo.music.core.designsystem.component.MaigoCover
import party.maigo.music.core.designsystem.component.MaigoGridCard
import party.maigo.music.core.designsystem.component.MaigoListRow
import party.maigo.music.core.designsystem.component.MaigoTrackRow
import party.maigo.music.core.designsystem.theme.MaigoSizes
import party.maigo.music.core.designsystem.theme.MaigoTheme

/** Horizontal padding of a grid cell in [column]: the screen margin outside, half the column gap inside. */
private fun Modifier.cellPadding(column: Int, sizes: MaigoSizes): Modifier {
    val half: Dp = sizes.gridColumnGap / 2
    val outer = sizes.screenHorizontalPadding
    return padding(
        start = if (column == 0) outer else half,
        end = if (column == 0) half else outer,
        bottom = sizes.gridRowGap
    )
}

@Composable
internal fun TrackFavorite(track: FavoriteTrackUi, targets: FavoritesTargets) {
    val sizes = MaigoTheme.sizes
    MaigoTrackRow(
        title = track.title,
        artists = track.artist.ifEmpty { null },
        durationText = track.durationText,
        onMoreClick = { targets.menu(track.menu) },
        modifier = Modifier.fillMaxWidth(),
        leadingCover = { MaigoCover(track.cover, track.placeholder, MaigoTheme.shapes.tile, sizes.trackCover) },
        favoriteState = track.favorite,
        onLongClick = { targets.menu(track.menu) },
        onLongClickLabel = targets.menuLabel
    )
}

@Composable
internal fun AlbumFavorite(album: FavoriteAlbumUi, column: Int, targets: FavoritesTargets) {
    MaigoGridCard(
        title = album.name,
        subtitle = album.artist,
        cover = { size -> MaigoCover(album.cover, album.placeholder, MaigoTheme.shapes.line, size) },
        modifier = Modifier.cellPadding(column, MaigoTheme.sizes),
        onClick = { targets.onOpenAlbum(album.id) },
        onLongClick = { targets.menu(album.menu) },
        onLongClickLabel = targets.menuLabel
    )
}

@Composable
internal fun ArtistFavorite(artist: FavoriteArtistUi, targets: FavoritesTargets) {
    MaigoListRow(
        title = artist.name,
        subtitle = pluralStringResource(R.plurals.favorites_albums, artist.albumCount, artist.albumCount),
        cover = { MaigoCover(artist.cover, artist.placeholder, CircleShape, MaigoTheme.sizes.listCover) },
        modifier = Modifier.fillMaxWidth(),
        onClick = { targets.onOpenArtist(artist.id) },
        onMoreClick = { targets.menu(artist.menu) },
        onLongClick = { targets.menu(artist.menu) },
        onLongClickLabel = targets.menuLabel
    )
}
