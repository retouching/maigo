package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.collections.immutable.ImmutableList
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.library.MenuTarget

internal const val MENU_HEADER_TAG = "menu-header"
internal const val MENU_HEADER_COVER_TAG = "menu-header-cover"

/** One artist a track menu can open, named by the caller (the menu target only holds ids). */
@Immutable
data class MaigoMenuArtist(val id: String, val name: String)

/**
 * What the menu entries do. [onFavorite] and [onPin] keep the sheet open: the caller feeds the sheet the updated
 * target and the entry changes in place. The two « go to » callbacks run, then the sheet closes through
 * [onDismiss]; Back and the veil call [onDismiss] too.
 */
@Immutable
class MaigoItemMenuCallbacks(
    val onFavorite: () -> Unit,
    val onPin: () -> Unit,
    val onGoToAlbum: (albumId: String) -> Unit,
    val onGoToArtist: (artistId: String) -> Unit,
    val onDismiss: () -> Unit
)

/**
 * The « … » menu of a track, an album, an artist or a playlist (validated mockups 5.1 to 5.7): a [MaigoBottomSheet]
 * with the header (44dp cover, the name, the [subtitle] the caller words: artists of a track or an album, the album
 * count of an artist, « owner, N tracks » of a playlist), then groups split by thin lines. Playback entries (Play,
 * Shuffle, Play next, Add to queue) and Download are always listed but disabled for now: announced as disabled and
 * inert. Favorite is not offered for a playlist, Pin is offered for albums, artists and playlists, « Go to » for
 * tracks and albums. A track names [artists] one entry each when it has several; the entries for a missing album
 * or artist are left out.
 */
@Composable
fun MaigoItemMenuSheet(
    target: MenuTarget,
    subtitle: String,
    artists: ImmutableList<MaigoMenuArtist>,
    callbacks: MaigoItemMenuCallbacks,
    modifier: Modifier = Modifier
) {
    MaigoBottomSheet(onDismiss = callbacks.onDismiss, modifier = modifier) {
        MenuHeader(target, subtitle)
        when (target) {
            is MenuTarget.Track -> TrackEntries(target, artists, callbacks)
            is MenuTarget.Album -> AlbumEntries(target, callbacks)
            is MenuTarget.Artist -> ArtistEntries(target, callbacks)
            is MenuTarget.Playlist -> PlaylistEntries(target, callbacks)
        }
    }
}

private fun MenuTarget.title(): String = when (this) {
    is MenuTarget.Track -> title
    is MenuTarget.Album -> name
    is MenuTarget.Artist -> name
    is MenuTarget.Playlist -> name
}

@Composable
private fun MenuHeader(target: MenuTarget, subtitle: String) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val shape: Shape = if (target is MenuTarget.Artist) CircleShape else MaigoTheme.shapes.tile
    val placeholder = remember(target.id) { coverPlaceholderFor(target.id) }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = sizes.screenHorizontalPadding,
                    end = sizes.screenHorizontalPadding,
                    top = sizes.menuHeaderTop,
                    bottom = sizes.menuHeaderBottom
                )
                .testTag(MENU_HEADER_TAG),
            horizontalArrangement = Arrangement.spacedBy(sizes.menuHeaderGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MaigoCover(
                model = target.cover,
                placeholder = placeholder,
                shape = shape,
                size = sizes.menuHeaderCover,
                modifier = Modifier.testTag(MENU_HEADER_COVER_TAG)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = target.title(),
                    style = MaigoTheme.typography.listTitle,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fixedLineHeight(MaigoTheme.typography.listTitle)
                )
                Text(
                    text = subtitle,
                    style = MaigoTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fixedLineHeight(MaigoTheme.typography.bodySmall)
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(sizes.divider).background(colors.divider))
    }
}
