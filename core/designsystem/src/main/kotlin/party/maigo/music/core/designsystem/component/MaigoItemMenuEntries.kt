package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.collections.immutable.ImmutableList
import party.maigo.music.core.designsystem.R
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.library.MenuTarget

@Composable
internal fun MenuSeparator() {
    val sizes = MaigoTheme.sizes
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = sizes.menuSeparatorPadding)
            .height(sizes.divider)
            .background(MaigoTheme.colors.divider)
    )
}

@Composable
internal fun PlaybackEntries(all: Boolean) {
    if (all) {
        MenuEntry(MaigoIcons.PlayOutline, stringResource(R.string.maigo_play), enabled = false, onClick = {})
        MenuEntry(MaigoIcons.Shuffle, stringResource(R.string.maigo_shuffle), enabled = false, onClick = {})
    }
    MenuEntry(MaigoIcons.ListPlus, stringResource(R.string.maigo_play_next), enabled = false, onClick = {})
    MenuEntry(MaigoIcons.ListEnd, stringResource(R.string.maigo_add_to_queue), enabled = false, onClick = {})
}

@Composable
internal fun DownloadEntry() {
    MenuEntry(MaigoIcons.Download, stringResource(R.string.maigo_download), enabled = false, onClick = {})
}

@Composable
internal fun FavoriteEntry(favorite: Boolean, onClick: () -> Unit) {
    if (favorite) {
        MenuEntry(
            icon = MaigoIcons.HeartFilled,
            label = stringResource(R.string.maigo_favorite_remove),
            highlighted = true,
            onClick = onClick
        )
    } else {
        MenuEntry(MaigoIcons.Heart, stringResource(R.string.maigo_favorite_add), onClick = onClick)
    }
}

@Composable
internal fun PinEntry(pinned: Boolean, onClick: () -> Unit) {
    if (pinned) {
        MenuEntry(MaigoIcons.PinOff, stringResource(R.string.maigo_unpin), onClick = onClick)
    } else {
        MenuEntry(MaigoIcons.Pin, stringResource(R.string.maigo_pin), onClick = onClick)
    }
}

@Composable
internal fun TrackEntries(
    target: MenuTarget.Track,
    artists: ImmutableList<MaigoMenuArtist>,
    callbacks: MaigoItemMenuCallbacks
) {
    PlaybackEntries(all = false)
    MenuSeparator()
    FavoriteEntry(target.favorite, callbacks.onFavorite)
    DownloadEntry()
    if (target.albumId != null || artists.isNotEmpty()) {
        MenuSeparator()
        target.albumId?.let { albumId ->
            MenuEntry(MaigoIcons.Disc, stringResource(R.string.maigo_go_to_album)) {
                callbacks.onGoToAlbum(albumId)
                callbacks.onDismiss()
            }
        }
        artists.forEach { artist ->
            val label = if (artists.size == 1) stringResource(R.string.maigo_go_to_artist) else artist.name
            MenuEntry(MaigoIcons.User, label) {
                callbacks.onGoToArtist(artist.id)
                callbacks.onDismiss()
            }
        }
    }
}

@Composable
internal fun AlbumEntries(target: MenuTarget.Album, callbacks: MaigoItemMenuCallbacks) {
    PlaybackEntries(all = true)
    MenuSeparator()
    FavoriteEntry(target.favorite, callbacks.onFavorite)
    PinEntry(target.pinned, callbacks.onPin)
    DownloadEntry()
    target.artistId?.let { artistId ->
        MenuSeparator()
        MenuEntry(MaigoIcons.User, stringResource(R.string.maigo_go_to_artist)) {
            callbacks.onGoToArtist(artistId)
            callbacks.onDismiss()
        }
    }
}

@Composable
internal fun ArtistEntries(target: MenuTarget.Artist, callbacks: MaigoItemMenuCallbacks) {
    PlaybackEntries(all = true)
    MenuSeparator()
    FavoriteEntry(target.favorite, callbacks.onFavorite)
    PinEntry(target.pinned, callbacks.onPin)
    DownloadEntry()
}

@Composable
internal fun PlaylistEntries(target: MenuTarget.Playlist, callbacks: MaigoItemMenuCallbacks) {
    PlaybackEntries(all = true)
    MenuSeparator()
    PinEntry(target.pinned, callbacks.onPin)
    DownloadEntry()
}

/**
 * One menu entry, 52dp high: a 20dp icon (`textSecondary`, `primary` when [highlighted]) and the label (14sp). A
 * disabled entry is drawn in `placeholder`, announced as disabled and does nothing.
 */
@Composable
internal fun MenuEntry(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sizes.menuEntryHeight)
            .maigoFocusRing(interactionSource, MaigoTheme.shapes.tile)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = sizes.menuEntryHorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(sizes.menuEntryGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(sizes.rowIcon),
            tint = when {
                !enabled -> colors.placeholder
                highlighted -> colors.primary
                else -> colors.textSecondary
            }
        )
        Text(
            text = label,
            style = MaigoTheme.typography.bodyLarge,
            color = if (enabled) colors.text else colors.placeholder,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
