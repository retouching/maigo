package party.maigo.music.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import party.maigo.music.core.designsystem.component.MaigoCover
import party.maigo.music.core.designsystem.component.MaigoItemMenuCallbacks
import party.maigo.music.core.designsystem.component.MaigoItemMenuSheet
import party.maigo.music.core.designsystem.component.MaigoListRow
import party.maigo.music.core.designsystem.component.MaigoSectionHeader
import party.maigo.music.core.designsystem.component.MaigoTrackRow
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.core.model.search.SearchFilter

internal fun LazyListScope.results(results: SearchResultsUi, filter: SearchFilter, targets: SearchTargets) {
    val seeAll = { kind: SearchFilter -> targets.onAction(SearchAction.SelectFilter(kind)) }
    val grouped = filter == SearchFilter.All
    if (results.tracks.isNotEmpty()) {
        if (grouped) {
            groupHeader("tracks", R.string.search_tracks, results.moreTracks) { seeAll(SearchFilter.Tracks) }
        }
        items(items = results.tracks, key = { it.key }, contentType = { TYPE_TRACK }) { TrackResult(it, targets) }
    }
    if (results.artists.isNotEmpty()) {
        if (grouped) {
            groupHeader("artists", R.string.search_artists, results.moreArtists) { seeAll(SearchFilter.Artists) }
        }
        items(items = results.artists, key = { it.key }, contentType = { TYPE_ARTIST }) { ArtistResult(it, targets) }
    }
    if (results.albums.isNotEmpty()) {
        if (grouped) {
            groupHeader("albums", R.string.search_albums, results.moreAlbums) { seeAll(SearchFilter.Albums) }
        }
        items(items = results.albums, key = { it.key }, contentType = { TYPE_ALBUM }) {
            AlbumResult(it, showYear = filter == SearchFilter.Albums, targets = targets)
        }
    }
}

private fun LazyListScope.groupHeader(id: String, title: Int, more: Boolean, onSeeAll: () -> Unit) {
    item(key = "header-$id", contentType = TYPE_HEADER) {
        HeaderRow(
            title = stringResource(title),
            actionLabel = if (more) stringResource(R.string.search_see_all) else null,
            onAction = onSeeAll
        )
    }
}

@Composable
internal fun HeaderRow(title: String, actionLabel: String?, onAction: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MaigoSectionHeader(title)
        if (actionLabel != null) HeaderAction(actionLabel, onAction)
    }
}

@Composable
private fun TrackResult(track: SearchTrackUi, targets: SearchTargets) {
    val sizes = MaigoTheme.sizes
    MaigoTrackRow(
        title = track.title,
        artists = track.artist.ifEmpty { null },
        durationText = track.durationText,
        onMoreClick = { targets.menu(track.menu) },
        modifier = Modifier.fillMaxWidth(),
        leadingCover = { MaigoCover(track.cover, track.placeholder, MaigoTheme.shapes.tile, sizes.trackCover) },
        onLongClick = { targets.menu(track.menu) },
        onLongClickLabel = targets.menuLabel
    )
}

@Composable
private fun ArtistResult(artist: SearchArtistUi, targets: SearchTargets) {
    MaigoListRow(
        title = artist.name,
        subtitle = stringResource(R.string.search_artist),
        cover = {
            MaigoCover(artist.cover, artist.placeholder, CircleShape, MaigoTheme.sizes.listCover)
        },
        modifier = Modifier.fillMaxWidth(),
        onClick = { targets.openArtist(artist.id) },
        onMoreClick = { targets.menu(artist.menu) },
        onLongClick = { targets.menu(artist.menu) },
        onLongClickLabel = targets.menuLabel
    )
}

@Composable
private fun AlbumResult(album: SearchAlbumUi, showYear: Boolean, targets: SearchTargets) {
    val subtitle = when {
        showYear -> listOfNotNull(album.artist.ifEmpty { null }, album.year?.toString()).joinToString(", ")
        album.artist.isEmpty() -> stringResource(R.string.search_album)
        else -> stringResource(R.string.search_album_by, album.artist)
    }
    MaigoListRow(
        title = album.name,
        subtitle = subtitle.ifEmpty { null },
        cover = { MaigoCover(album.cover, album.placeholder, MaigoTheme.shapes.tile, MaigoTheme.sizes.listCover) },
        modifier = Modifier.fillMaxWidth(),
        onClick = { targets.openAlbum(album.id) },
        onMoreClick = { targets.menu(album.menu) },
        onLongClick = { targets.menu(album.menu) },
        onLongClickLabel = targets.menuLabel
    )
}

@Composable
internal fun SearchMenuSheet(menu: SearchMenuUi, targets: SearchTargets) {
    val artistLabel = stringResource(R.string.search_artist)
    val callbacks = remember(targets) {
        MaigoItemMenuCallbacks(
            onFavorite = { targets.onAction(SearchAction.MenuToggleFavorite) },
            onPin = { targets.onAction(SearchAction.MenuTogglePin) },
            // The sheet calls onDismiss (CloseMenu) right after a « go to » entry, so the menu is closed once.
            onGoToAlbum = targets::openAlbum,
            onGoToArtist = targets::openArtist,
            onDismiss = { targets.onAction(SearchAction.CloseMenu) }
        )
    }
    MaigoItemMenuSheet(
        target = menu.target,
        subtitle = if (menu.target is MenuTarget.Artist) artistLabel else menu.subtitle,
        artists = menu.artists,
        callbacks = callbacks
    )
}
