package party.maigo.music.feature.library.artist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import party.maigo.music.core.designsystem.component.MaigoActionRow
import party.maigo.music.core.designsystem.component.MaigoCover
import party.maigo.music.core.designsystem.component.MaigoDetailHeader
import party.maigo.music.core.designsystem.component.MaigoDetailSkeletonKind
import party.maigo.music.core.designsystem.component.MaigoGridCard
import party.maigo.music.core.designsystem.component.MaigoSectionHeader
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.feature.library.R
import party.maigo.music.feature.library.detail.DetailEmptyTexts
import party.maigo.music.feature.library.detail.DetailMenuSheet
import party.maigo.music.feature.library.detail.DetailPageAction
import party.maigo.music.feature.library.detail.DetailPageScaffold

private const val TYPE_HEADER = "header"
private const val TYPE_ACTIONS = "actions"
private const val TYPE_SECTION = "section"
private const val TYPE_ALBUMS = "albums"

/**
 * The artist page (validated mockups 3.1 to 3.3 and 5.6): the round image (the silhouette without one), the name,
 * « 4 albums », the same action row as the album (heart, download, « … », shuffle and play; download, shuffle and
 * play disabled until downloads and playback exist), then « Albums » over a 2 column grid, newest first, each card
 * with its year. A tap on a card opens the album.
 */
@Composable
fun ArtistScreen(
    state: ArtistUiState,
    onAction: (ArtistAction) -> Unit,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val emptyTexts = DetailEmptyTexts(
        noConnection = stringResource(R.string.library_artist_offline_body),
        serverUnreachable = stringResource(R.string.library_artist_server_unreachable_body)
    )
    val onPageAction = remember(onAction) { { action: DetailPageAction -> onAction(ArtistAction.Page(action)) } }
    DetailPageScaffold(
        page = state.page,
        emptyTexts = emptyTexts,
        skeleton = MaigoDetailSkeletonKind.Artist,
        onBack = onBack,
        onPageAction = onPageAction,
        modifier = modifier,
        overlay = {
            state.menu?.let { menu ->
                val albums = (menu.target as? MenuTarget.Artist)?.albumCount ?: 0
                DetailMenuSheet(
                    menu = menu,
                    onFavorite = { onAction(ArtistAction.MenuToggleFavorite) },
                    onPin = { onAction(ArtistAction.MenuTogglePin) },
                    onGoToAlbum = onOpenAlbum,
                    onGoToArtist = {},
                    onDismiss = { onAction(ArtistAction.CloseMenu) },
                    subtitle = pluralStringResource(R.plurals.library_albums, albums, albums)
                )
            }
        }
    ) { artist -> artistItems(artist, onAction, onOpenAlbum) }
}

private fun LazyListScope.artistItems(
    artist: ArtistUi,
    onAction: (ArtistAction) -> Unit,
    onOpenAlbum: (String) -> Unit
) {
    item(key = "header", contentType = TYPE_HEADER) {
        MaigoDetailHeader(
            title = artist.name,
            art = artist.art,
            meta = pluralStringResource(R.plurals.library_albums, artist.albumCount, artist.albumCount),
            modifier = Modifier.padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding)
        )
    }
    item(key = "actions", contentType = TYPE_ACTIONS) {
        MaigoActionRow(
            onShuffleClick = {},
            onPlayClick = {},
            modifier = Modifier.padding(top = MaigoTheme.sizes.actionRowTop, bottom = MaigoTheme.sizes.actionRowBottom),
            favoriteState = artist.favorite,
            onFavoriteClick = { onAction(ArtistAction.ToggleFavorite) },
            downloadEnabled = false,
            onMoreClick = { onAction(ArtistAction.OpenMenu(artist.menu)) },
            playEnabled = false
        )
    }
    if (artist.rows.isEmpty()) return
    item(key = "section", contentType = TYPE_SECTION) {
        MaigoSectionHeader(
            title = stringResource(R.string.library_albums_section),
            modifier = Modifier.padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding)
        )
    }
    items(items = artist.rows, key = { it.key }, contentType = { TYPE_ALBUMS }) { row ->
        AlbumRow(row, onOpenAlbum)
    }
}

@Composable
private fun AlbumRow(row: ArtistAlbumRowUi, onOpenAlbum: (String) -> Unit) {
    val sizes = MaigoTheme.sizes
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = sizes.screenHorizontalPadding)
            .padding(bottom = sizes.gridRowGap),
        horizontalArrangement = Arrangement.spacedBy(sizes.gridColumnGap)
    ) {
        AlbumCard(row.first, onOpenAlbum, Modifier.weight(1f))
        if (row.second != null) {
            AlbumCard(row.second, onOpenAlbum, Modifier.weight(1f))
        } else {
            Box(Modifier.weight(1f))
        }
    }
}

@Composable
private fun AlbumCard(album: ArtistAlbumUi, onOpenAlbum: (String) -> Unit, modifier: Modifier) {
    MaigoGridCard(
        title = album.title,
        subtitle = album.yearText,
        cover = { size -> MaigoCover(album.cover, album.placeholder, RectangleShape, size) },
        modifier = modifier,
        onClick = { onOpenAlbum(album.id) }
    )
}
