package party.maigo.music.feature.library.album

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import party.maigo.music.core.designsystem.component.MaigoActionRow
import party.maigo.music.core.designsystem.component.MaigoDetailArt
import party.maigo.music.core.designsystem.component.MaigoDetailCoverItem
import party.maigo.music.core.designsystem.component.MaigoDetailHeader
import party.maigo.music.core.designsystem.component.MaigoDetailSkeletonKind
import party.maigo.music.core.designsystem.component.MaigoDiscHeader
import party.maigo.music.core.designsystem.component.MaigoListFooter
import party.maigo.music.core.designsystem.component.MaigoTrackRow
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.feature.library.R
import party.maigo.music.feature.library.detail.DetailEmptyTexts
import party.maigo.music.feature.library.detail.DetailMenuSheet
import party.maigo.music.feature.library.detail.DetailPageAction
import party.maigo.music.feature.library.detail.DetailPageScaffold
import party.maigo.music.feature.library.detail.detailMetaText

private const val TYPE_HEADER = "header"
private const val TYPE_ACTIONS = "actions"
private const val TYPE_DISC = "disc"
private const val TYPE_TRACK = "track"
private const val TYPE_FOOTER = "footer"

/**
 * The album page (validated mockups 2.1 to 2.7, 5.1 to 5.5 and 8.6): header, « 2024, 12 titres, 52 min », the
 * action row (heart, download, « … », shuffle and play; download, shuffle and play disabled until downloads and
 * playback exist), the tracks with « Disque N » headers when there are several discs, and the footer. A tap on a
 * track does nothing; its « … » opens the track menu.
 */
@Composable
fun AlbumScreen(
    state: AlbumUiState,
    onAction: (AlbumAction) -> Unit,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val emptyTexts = DetailEmptyTexts(
        noConnection = stringResource(R.string.library_album_offline_body),
        serverUnreachable = stringResource(R.string.library_album_server_unreachable_body)
    )
    val onPageAction = remember(onAction) { { action: DetailPageAction -> onAction(AlbumAction.Page(action)) } }
    DetailPageScaffold(
        page = state.page,
        emptyTexts = emptyTexts,
        skeleton = MaigoDetailSkeletonKind.Album,
        onBack = onBack,
        onPageAction = onPageAction,
        modifier = modifier,
        overlay = {
            state.menu?.let { menu ->
                DetailMenuSheet(
                    menu = menu,
                    onFavorite = { onAction(AlbumAction.MenuToggleFavorite) },
                    onPin = { onAction(AlbumAction.MenuTogglePin) },
                    onGoToAlbum = onOpenAlbum,
                    onGoToArtist = onOpenArtist,
                    onDismiss = { onAction(AlbumAction.CloseMenu) }
                )
            }
        }
    ) { album -> albumItems(album, onAction, onOpenArtist) }
}

private fun LazyListScope.albumItems(album: AlbumUi, onAction: (AlbumAction) -> Unit, onOpenArtist: (String) -> Unit) {
    item(key = "header", contentType = TYPE_HEADER) { AlbumHeader(album, onOpenArtist) }
    item(key = "actions", contentType = TYPE_ACTIONS) {
        MaigoActionRow(
            onShuffleClick = {},
            onPlayClick = {},
            modifier = Modifier.padding(top = MaigoTheme.sizes.actionRowTop, bottom = MaigoTheme.sizes.actionRowBottom),
            favoriteState = album.favorite,
            onFavoriteClick = { onAction(AlbumAction.ToggleFavorite) },
            downloadEnabled = false,
            onMoreClick = { onAction(AlbumAction.OpenMenu(album.menu)) },
            playEnabled = false
        )
    }
    items(
        items = album.rows,
        key = { it.key },
        contentType = { if (it is AlbumRowUi.Disc) TYPE_DISC else TYPE_TRACK }
    ) { row ->
        when (row) {
            is AlbumRowUi.Disc -> MaigoDiscHeader(
                number = row.number,
                modifier = Modifier.padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding)
            )
            is AlbumRowUi.Track -> MaigoTrackRow(
                title = row.title,
                artists = row.artists,
                durationText = row.durationText,
                onMoreClick = { onAction(AlbumAction.OpenMenu(row.menu)) },
                modifier = Modifier.fillMaxWidth(),
                number = row.number,
                favoriteState = row.favorite
            )
        }
    }
    item(key = "footer", contentType = TYPE_FOOTER) {
        MaigoListFooter(detailMetaText(year = null, trackCount = album.meta.trackCount, duration = album.meta.duration))
    }
}

@Composable
private fun AlbumHeader(album: AlbumUi, onOpenArtist: (String) -> Unit) {
    val art = remember(album.cover, album.placeholder) {
        MaigoDetailArt.Album(MaigoDetailCoverItem(album.cover, album.placeholder))
    }
    val artistId = album.artistId
    MaigoDetailHeader(
        title = album.title,
        art = art,
        meta = detailMetaText(album.meta.year, album.meta.trackCount, album.meta.duration),
        modifier = Modifier.padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding),
        subtitle = album.artistName,
        onSubtitleClick = artistId?.let { id -> { onOpenArtist(id) } }
    )
}
