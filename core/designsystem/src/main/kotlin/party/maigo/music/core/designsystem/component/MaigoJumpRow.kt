package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import kotlinx.collections.immutable.ImmutableList
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

internal const val JUMP_ROW_TAG = "jump-row"
internal const val JUMP_BUTTON_TAG = "jump-button"

/** One section button of [MaigoJumpRow]: its [icon], the [contentDescription] naming the section, [selected]. */
@Immutable
data class MaigoJumpItem(
    val icon: ImageVector,
    val contentDescription: String,
    val selected: Boolean,
    val onClick: () -> Unit
)

/**
 * Settings jump row (validated mockup 9.1, classes `.jump` and `.jb`), fixed at the top of the page: a `surface`
 * track (22dp radius, 3dp padding) of [items], each a 40 by 34dp button with a 17dp radius and an 18dp icon, 2dp
 * apart. The [selected] button is `surfaceHigh` with `text`, the others `textSecondary`. A magnifier button
 * ([onSearchClick], named [searchDescription]) closes the track after an 8dp gap. Each button is a tab with a
 * selected state, grouped for screen readers. The 48dp touch area is the platform's minimum touch target: it
 * reaches 4dp past the visual box on the left and right and 7dp above and below (tested), the nearest button
 * winning in the 2dp gaps.
 */
@Composable
fun MaigoJumpRow(
    items: ImmutableList<MaigoJumpItem>,
    searchDescription: String,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sizes = MaigoTheme.sizes
    Row(
        modifier = modifier
            .testTag(JUMP_ROW_TAG)
            .clip(MaigoTheme.shapes.card)
            .background(MaigoTheme.colors.surface)
            .padding(sizes.jumpPadding)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(sizes.jumpGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { item ->
            JumpButton(item.icon, item.contentDescription, item.selected, item.onClick, Role.Tab, tagged = true)
        }
        if (items.isNotEmpty()) Spacer(Modifier.width(sizes.jumpSearchGap - sizes.jumpGap * 2))
        JumpButton(MaigoIcons.Search, searchDescription, false, onSearchClick, Role.Button, tagged = false)
    }
}

@Composable
private fun JumpButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
    role: Role,
    tagged: Boolean
) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val shape = remember(sizes.jumpButtonRadius) { RoundedCornerShape(sizes.jumpButtonRadius) }
    val interactionSource = remember { MutableInteractionSource() }
    val base = Modifier
        .size(sizes.jumpButtonWidth, sizes.jumpButtonHeight)
        .then(if (tagged) Modifier.testTag(JUMP_BUTTON_TAG) else Modifier)
        .clip(shape)
        .background(if (selected) colors.surfaceHigh else Color.Transparent)
        .maigoFocusRing(interactionSource, shape)
    val action = if (role == Role.Tab) {
        base.selectable(
            selected = selected,
            interactionSource = interactionSource,
            indication = ripple(),
            role = role,
            onClick = onClick
        )
    } else {
        base.clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            role = role,
            onClick = onClick
        )
    }
    Box(modifier = action, contentAlignment = Alignment.Center) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(sizes.jumpIcon),
            tint = if (selected) colors.text else colors.textSecondary
        )
    }
}
