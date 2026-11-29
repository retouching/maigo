package party.maigo.music.feature.library.playlist

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import party.maigo.music.core.designsystem.component.MaigoActionRow
import party.maigo.music.core.designsystem.component.MaigoCover
import party.maigo.music.core.designsystem.component.MaigoDetailHeader
import party.maigo.music.core.designsystem.component.MaigoDetailSkeletonKind
import party.maigo.music.core.designsystem.component.MaigoTrackRow
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.feature.library.R
import party.maigo.music.feature.library.detail.DetailEmptyTexts
import party.maigo.music.feature.library.detail.DetailMenuSheet
import party.maigo.music.feature.library.detail.DetailMenuUi
import party.maigo.music.feature.library.detail.DetailPageAction
import party.maigo.music.feature.library.detail.DetailPageScaffold
import party.maigo.music.feature.library.detail.detailMetaText

private const val TYPE_HEADER = "header"
private const val TYPE_ACTIONS = "actions"
private const val TYPE_TRACK = "track"

/**
 * The playlist page (validated mockups 4.1, 4.2 and 5.7): the mosaic or the cover of the server, the name, the
 * owner, « 32 titres, 2 h 04 », an action row without a heart (Subsonic does not star playlists: download, « … »,
 * shuffle and play; download, shuffle and play disabled until downloads and playback exist), then the tracks with
 * their 40dp cover and their artist. A tap on a track does nothing; its « … » opens the track menu.
 */
@Composable
fun PlaylistScreen(
    state: PlaylistUiState,
    onAction: (PlaylistAction) -> Unit,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val emptyTexts = DetailEmptyTexts(
        noConnection = stringResource(R.string.library_playlist_offline_body),
        serverUnreachable = stringResource(R.string.library_playlist_server_unreachable_body)
    )
    val onPageAction = remember(onAction) { { action: DetailPageAction -> onAction(PlaylistAction.Page(action)) } }
    DetailPageScaffold(
        page = state.page,
        emptyTexts = emptyTexts,
        skeleton = MaigoDetailSkeletonKind.Playlist,
        onBack = onBack,
        onPageAction = onPageAction,
        modifier = modifier,
        overlay = {
            state.menu?.let { menu ->
                DetailMenuSheet(
                    menu = menu,
                    onFavorite = { onAction(PlaylistAction.MenuToggleFavorite) },
                    onPin = { onAction(PlaylistAction.MenuTogglePin) },
                    onGoToAlbum = onOpenAlbum,
                    onGoToArtist = onOpenArtist,
                    onDismiss = { onAction(PlaylistAction.CloseMenu) },
                    subtitle = menuSubtitle(menu)
                )
            }
        }
    ) { playlist -> playlistItems(playlist, onAction) }
}

/** « alice, 32 titres » under the name of the playlist menu; a track menu keeps its own line. */
@Composable
private fun menuSubtitle(menu: DetailMenuUi): String {
    val target = menu.target as? MenuTarget.Playlist ?: return menu.subtitle
    val tracks = pluralStringResource(R.plurals.library_tracks, target.songCount, target.songCount)
    return remember(target.owner, tracks) {
        listOfNotNull(target.owner?.takeIf { it.isNotBlank() }, tracks).joinToString(", ")
    }
}

private fun LazyListScope.playlistItems(playlist: PlaylistUi, onAction: (PlaylistAction) -> Unit) {
    item(key = "header", contentType = TYPE_HEADER) {
        MaigoDetailHeader(
            title = playlist.title,
            art = playlist.art,
            meta = detailMetaText(playlist.meta.year, playlist.meta.trackCount, playlist.meta.duration),
            modifier = Modifier.padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding),
            subtitle = playlist.owner
        )
    }
    item(key = "actions", contentType = TYPE_ACTIONS) {
        MaigoActionRow(
            onShuffleClick = {},
            onPlayClick = {},
            modifier = Modifier.padding(top = MaigoTheme.sizes.actionRowTop, bottom = MaigoTheme.sizes.actionRowBottom),
            downloadEnabled = false,
            onMoreClick = { onAction(PlaylistAction.OpenMenu(playlist.menu)) },
            playEnabled = false
        )
    }
    items(items = playlist.rows, key = { it.key }, contentType = { TYPE_TRACK }) { row ->
        MaigoTrackRow(
            title = row.title,
            artists = row.artists,
            durationText = row.durationText,
            onMoreClick = { onAction(PlaylistAction.OpenMenu(row.menu)) },
            modifier = Modifier.fillMaxWidth(),
            leadingCover = {
                MaigoCover(row.cover, row.placeholder, MaigoTheme.shapes.tile, MaigoTheme.sizes.trackCover)
            },
            favoriteState = row.favorite
        )
    }
}
