package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import party.maigo.music.core.designsystem.theme.MaigoTheme

/**
 * Compact filter pill, 30dp high with 12dp side padding. Selected: `primary` with `onPrimary` text (weight 500);
 * otherwise `surface` with `text`. The touch area is extended to 48dp. Without [onClick] the chip is inert: its
 * state is announced but it has no click action and no ripple. [onSheet] puts the unselected chip on `surfaceHigh`
 * (chips inside a bottom sheet, whose own background is `surface`); [multiSelect] makes it a
 * checkbox (checked / unchecked) instead of a radio button, for groups where several chips can be on.
 */
@Composable
fun MaigoFilterChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onSheet: Boolean = false,
    multiSelect: Boolean = false
) {
    val colors = MaigoTheme.colors
    val shape = MaigoTheme.shapes.pill
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = MaigoTheme.sizes.chipHeight)
            .clip(shape)
            .background(
                if (selected) {
                    colors.primary
                } else if (onSheet) {
                    colors.surfaceHigh
                } else {
                    colors.surface
                }
            )
            .maigoFocusRing(interactionSource, shape)
            .then(
                if (onClick == null) {
                    // Inert: the state is still announced, without click action or ripple.
                    Modifier.semantics(mergeDescendants = true) {
                        if (multiSelect) {
                            toggleableState = ToggleableState(selected)
                            role = Role.Checkbox
                        } else {
                            this.selected = selected
                            role = Role.RadioButton
                        }
                    }
                } else if (multiSelect) {
                    Modifier.toggleable(
                        value = selected,
                        interactionSource = interactionSource,
                        indication = ripple(),
                        role = Role.Checkbox,
                        onValueChange = { onClick() }
                    )
                } else {
                    Modifier.selectable(
                        selected = selected,
                        interactionSource = interactionSource,
                        indication = ripple(),
                        role = Role.RadioButton,
                        onClick = onClick
                    )
                }
            )
            .padding(horizontal = MaigoTheme.sizes.chipHorizontalPadding),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = if (selected) {
                MaigoTheme.typography.chip.copy(fontWeight = FontWeight.Medium)
            } else {
                MaigoTheme.typography.chip
            },
            color = if (selected) colors.onPrimary else colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Row of [MaigoFilterChip]s: 6dp between chips, one selectable group so the selected state is announced. */
@Composable
fun MaigoFilterChipRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(MaigoTheme.sizes.chipGap),
        content = content
    )
}
