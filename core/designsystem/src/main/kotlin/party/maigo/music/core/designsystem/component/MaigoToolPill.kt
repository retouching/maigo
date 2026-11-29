package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import party.maigo.music.core.designsystem.theme.MaigoTheme

internal const val TOOL_PILL_TAG = "tool-pill"

/**
 * Pill of the library and search toolbars (validated mockups 7.1 and 7.2, class `.tool`): 30dp high, 12dp side
 * padding, a 16dp [icon] then the [label] (12.5sp). Idle: `surface` with `text`. [active]: `primary` with
 * `onPrimary` (weight 500) and, when [count] is not null, a 16dp count bubble (`onPrimary` with `primary` text,
 * 10.5sp 700). The touch area is extended to 48dp. Lay the pills out 6dp apart (`sizes.chipGap`) in a row that
 * wraps nothing: the caller keeps the row inside the screen width.
 */
@Composable
fun MaigoToolPill(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null
) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val shape = MaigoTheme.shapes.pill
    val interactionSource = remember { MutableInteractionSource() }
    val contentColor = if (active) colors.onPrimary else colors.text
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = sizes.chipHeight)
            .testTag(TOOL_PILL_TAG)
            .clip(shape)
            .background(if (active) colors.primary else colors.surface)
            .maigoFocusRing(interactionSource, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = sizes.chipHorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(sizes.toolGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(sizes.toolIcon),
            tint = contentColor
        )
        Text(
            text = label,
            style = if (active) {
                MaigoTheme.typography.chip.copy(fontWeight = FontWeight.Medium)
            } else {
                MaigoTheme.typography.chip
            },
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (active && count != null) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = sizes.toolBadge, minHeight = sizes.toolBadge)
                    .clip(CircleShape)
                    .background(colors.onPrimary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = remember(count) { count.toString() },
                    style = MaigoTheme.typography.toolBadge,
                    color = colors.primary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = sizes.toolBadgePadding)
                )
            }
        }
    }
}

/**
 * Icon-only pill (view switch, sort button of the search): 30 by 30dp, 48dp to touch, same colors as
 * [MaigoToolPill] ([active] turns it `primary`). [contentDescription] is mandatory because the icon is actionable.
 */
@Composable
fun MaigoToolIconPill(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(sizes.chipHeight)
            .clip(CircleShape)
            .background(if (active) colors.primary else colors.surface)
            .maigoFocusRing(interactionSource, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(sizes.toolIcon),
            tint = if (active) colors.onPrimary else colors.text
        )
    }
}
