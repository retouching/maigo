package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import party.maigo.music.core.designsystem.theme.MaigoTheme

internal const val LIST_ROW_TAG = "list-row"
internal const val LIST_ROW_COVER_TAG = "list-row-cover"

/**
 * List line of the library, search results and pinned lists (validated mockups 7.2, 7.5 and 7.6, class `.lr`), 60dp
 * high at least. A 48dp [cover] slot (the caller draws a `MaigoCover` of `sizes.listCover`, clipped to 8dp, or to a
 * circle for an artist), then the [title] (14sp 500) and the optional [subtitle] (12sp `textSecondary`), each on
 * one line cut with « … ». At the end either the « … » button ([onMoreClick], a 48dp touch area whose icon centre
 * sits like the track rows') or any [trailing] content, which wins. Place it full width, without the screen
 * padding: the row adds the 18dp start margin. Everything but « … » is one merged accessibility node, clickable
 * only when [onClick] is given (no click action and no ripple otherwise). A long press calls [onLongClick]
 * (announced as an action named [onLongClickLabel]).
 */
@Composable
fun MaigoListRow(
    title: String,
    subtitle: String?,
    cover: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null
) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val endPadding = if (onMoreClick != null && trailing == null) {
        sizes.screenHorizontalPadding + sizes.trackMoreEndCenter - sizes.touchTarget / 2
    } else {
        sizes.screenHorizontalPadding
    }
    Row(
        modifier = modifier
            .heightIn(min = sizes.listMinHeight)
            .padding(start = sizes.screenHorizontalPadding, end = endPadding)
            .testTag(LIST_ROW_TAG),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = sizes.listMinHeight)
                .maigoFocusRing(interactionSource, MaigoTheme.shapes.tile)
                .then(
                    if (onClick == null) {
                        Modifier.semantics(mergeDescendants = true) {}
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
            horizontalArrangement = Arrangement.spacedBy(sizes.trackGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(sizes.listCover).testTag(LIST_ROW_COVER_TAG)) { cover() }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaigoTheme.typography.listTitle,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fixedLineHeight(MaigoTheme.typography.listTitle)
                )
                if (subtitle != null) {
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
            if (trailing != null) trailing()
        }
        if (trailing == null && onMoreClick != null) {
            Spacer(Modifier.width(sizes.trackGap - sizes.trackMoreOverlap))
            MaigoMoreButton(onMoreClick)
        }
    }
}
