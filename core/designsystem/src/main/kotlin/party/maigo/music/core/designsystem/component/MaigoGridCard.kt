package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import party.maigo.music.core.designsystem.theme.CoverPlaceholder
import party.maigo.music.core.designsystem.theme.MaigoTheme

private fun Modifier.optionalClick(
    interactionSource: MutableInteractionSource,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null
): Modifier = if (onClick == null) {
    this
} else {
    combinedClickable(
        interactionSource = interactionSource,
        indication = null,
        role = Role.Button,
        onLongClickLabel = onLongClickLabel,
        onLongClick = onLongClick,
        onClick = onClick
    )
}

/**
 * Grid cell of the library and of a page's albums (validated mockups 7.1 and 3.2, class `.gc`): a square cover over
 * the full width of the cell, clipped to 12dp, the title 8dp under it (13sp 500) and the subtitle (12sp
 * `textSecondary`), each on one line cut with « … ». The cell width is not known by the caller, so [cover] receives
 * the cover size to draw (a `MaigoCover` of that size). The grid itself is the caller's: 2 columns, 16dp between
 * rows, 12dp between columns. Only the cover ripples; without [onClick] the card is inert. A long press calls
 * [onLongClick] (announced as an action named [onLongClickLabel]).
 */
@Composable
fun MaigoGridCard(
    title: String,
    subtitle: String,
    cover: @Composable (size: Dp) -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null
) {
    val shape = MaigoTheme.shapes.line
    val interactionSource = remember { MutableInteractionSource() }
    BoxWithConstraints(modifier = modifier) {
        val coverSize = maxWidth
        Column(
            modifier = Modifier
                .width(coverSize)
                .maigoFocusRing(interactionSource, shape)
                .optionalClick(interactionSource, onClick, onLongClick, onLongClickLabel)
        ) {
            Box(
                modifier = Modifier
                    .size(coverSize)
                    .clip(shape)
                    .indication(interactionSource, if (onClick == null) null else ripple())
            ) { cover(coverSize) }
            Text(
                text = title,
                style = MaigoTheme.typography.cardTitle,
                color = MaigoTheme.colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(top = MaigoTheme.sizes.gridTitleGap)
                    .fixedLineHeight(MaigoTheme.typography.cardTitle)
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
}

/**
 * Artist card of the home rows (validated mockup 0.2, class `.card.rnd`): a 104dp round [cover] slot (the caller
 * draws a `MaigoCover` of `sizes.artistCard` in a circle) and the [name] centered under it on one line (13sp 500).
 */
@Composable
fun MaigoArtistCard(
    name: String,
    cover: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null
) {
    val sizes = MaigoTheme.sizes
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .width(sizes.artistCard)
            .optionalClick(interactionSource, onClick, onLongClick, onLongClickLabel)
    ) {
        Box(
            modifier = Modifier
                .size(sizes.artistCard)
                .maigoFocusRing(interactionSource, CircleShape)
                .clip(CircleShape)
                .indication(interactionSource, if (onClick == null) null else ripple())
        ) { cover() }
        Text(
            text = name,
            style = MaigoTheme.typography.cardTitle,
            color = MaigoTheme.colors.text,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(top = sizes.gridTitleGap)
                .fixedLineHeight(MaigoTheme.typography.cardTitle)
        )
    }
}

/**
 * Decade card of the home (validated mockup 0.2, class `.dec`): 128 by 72dp, 12dp radius, on the [placeholder]
 * gradient (derived from the decade, never from a cover), the [title] at the bottom start (Sora 16sp 700, `text`).
 */
@Composable
fun MaigoDecadeCard(
    title: String,
    placeholder: CoverPlaceholder,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val sizes = MaigoTheme.sizes
    val shape = MaigoTheme.shapes.line
    val interactionSource = remember { MutableInteractionSource() }
    val gradient = remember(placeholder) { Brush.linearGradient(listOf(placeholder.start, placeholder.end)) }
    Box(
        modifier = modifier
            .size(sizes.decadeWidth, sizes.decadeHeight)
            .clip(shape)
            .background(gradient)
            .maigoFocusRing(interactionSource, shape)
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = ripple(),
                        role = Role.Button,
                        onClick = onClick
                    )
                }
            ),
        contentAlignment = Alignment.BottomStart
    ) {
        Text(
            text = title,
            style = MaigoTheme.typography.decadeTitle,
            color = MaigoTheme.colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(start = sizes.decadeStartPadding, bottom = sizes.decadeBottomPadding)
                .fixedLineHeight(MaigoTheme.typography.decadeTitle)
        )
    }
}
