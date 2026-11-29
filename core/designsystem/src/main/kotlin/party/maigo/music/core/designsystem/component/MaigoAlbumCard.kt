package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import party.maigo.music.core.designsystem.theme.MaigoTheme

/**
 * Album card for horizontal rows (12dp between cards): a 128dp cover clipped to a 12dp radius ([cover] should be
 * a `RectangleShape` 128dp cover), the title 8dp under it (13sp 500) and the subtitle (12sp `textSecondary`),
 * each on one line cut with « … ». Only the cover is clipped and ripples. Without [onClick] the card is inert: no
 * click action and no ripple. A long press calls [onLongClick]
 * (announced as a custom action named [onLongClickLabel]).
 */
@Composable
fun MaigoAlbumCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    cover: @Composable () -> Unit
) {
    val sizes = MaigoTheme.sizes
    val shape = MaigoTheme.shapes.line
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .width(sizes.albumCover)
            .maigoFocusRing(interactionSource, shape)
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier.combinedClickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onLongClickLabel = onLongClickLabel,
                        onLongClick = onLongClick,
                        onClick = onClick
                    )
                }
            )
    ) {
        // Only the cover is rounded and shows the press ripple; the text area stays square.
        Box(
            modifier = Modifier
                .size(sizes.albumCover)
                .clip(shape)
                .indication(interactionSource, if (onClick == null) null else ripple())
        ) { cover() }
        Text(
            text = title,
            style = MaigoTheme.typography.cardTitle,
            color = MaigoTheme.colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = sizes.albumTextGap).fixedLineHeight(MaigoTheme.typography.cardTitle)
        )
        Text(
            text = subtitle,
            style = MaigoTheme.typography.bodySmall,
            color = MaigoTheme.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fixedLineHeight(MaigoTheme.typography.bodySmall)
        )
    }
}
