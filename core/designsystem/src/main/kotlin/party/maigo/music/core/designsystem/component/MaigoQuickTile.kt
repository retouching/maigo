package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

/**
 * Quick-access tile: `surface`, 48dp high, 8dp radius. [cover] fills the 48dp square at the start (give it a
 * `RectangleShape` cover: the tile rounds the corners). The title sits 8dp from the cover and 8dp from the end,
 * on one line cut with « … ». Tiles go in a 2-column grid with 8dp gaps. Without [onClick] the tile is inert: it
 * has no click action and no ripple (the destination screen does not exist yet). A long press calls
 * [onLongClick] (announced as a custom action named [onLongClickLabel]).
 */
@Composable
fun MaigoQuickTile(
    title: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    cover: @Composable () -> Unit
) {
    val sizes = MaigoTheme.sizes
    val shape = MaigoTheme.shapes.tile
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(sizes.tileHeight)
            .clip(shape)
            .background(MaigoTheme.colors.surface)
            .maigoFocusRing(interactionSource, shape)
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier.combinedClickable(
                        interactionSource = interactionSource,
                        indication = ripple(),
                        role = Role.Button,
                        onLongClickLabel = onLongClickLabel,
                        onLongClick = onLongClick,
                        onClick = onClick
                    )
                }
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(sizes.tileHeight)) { cover() }
        Text(
            text = title,
            style = MaigoTheme.typography.tileTitle,
            color = MaigoTheme.colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = sizes.tileTextPadding)
                .fixedLineHeight(MaigoTheme.typography.tileTitle)
        )
    }
}

/**
 * The « Favoris » tile: a `primary` to `favoritesGradientEnd` square with an `onPrimary` [icon] (the heart) as its
 * cover. The « Au hasard » category tile of a new account reuses it with the shuffle icon.
 */
@Composable
fun MaigoFavoritesTile(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = MaigoIcons.Heart,
    onClick: (() -> Unit)? = null
) {
    val colors = MaigoTheme.colors
    val gradient = remember(colors.primary, colors.favoritesGradientEnd) {
        Brush.linearGradient(listOf(colors.primary, colors.favoritesGradientEnd))
    }
    MaigoQuickTile(title = title, modifier = modifier, onClick = onClick) {
        Box(
            modifier = Modifier.size(MaigoTheme.sizes.tileHeight).background(gradient),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(MaigoTheme.sizes.tileHeartIcon),
                tint = colors.onPrimary
            )
        }
    }
}
