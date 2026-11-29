package party.maigo.music.core.designsystem.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import party.maigo.music.core.designsystem.theme.LocalAnimationsEnabled
import party.maigo.music.core.designsystem.theme.MaigoTheme

internal const val SWITCH_TAG = "switch"
private const val THUMB_MILLIS = 120

/**
 * Switch of the sheets (validated mockup 7.4, class `.sw`): a 40 by 24dp track, `primary` with an `onPrimary`
 * thumb when on, `surfaceHigh` with a `textSecondary` thumb when off, the 18dp thumb 3dp from the edge. With
 * [onCheckedChange] it toggles on its own (48dp touch area, announced as a switch); with null it only draws the
 * state, for a row that already toggles as a whole.
 */
@Composable
fun MaigoSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val animations = LocalAnimationsEnabled.current
    val interactionSource = remember { MutableInteractionSource() }
    val travel = sizes.switchWidth - sizes.switchThumb - sizes.switchInset * 2
    val thumbX by animateDpAsState(
        targetValue = if (checked) sizes.switchInset + travel else sizes.switchInset,
        animationSpec = if (animations) tween(THUMB_MILLIS) else snap(),
        label = "switch-thumb"
    )
    Box(
        modifier = modifier
            .then(if (onCheckedChange == null) Modifier else Modifier.minimumInteractiveComponentSize())
            .size(sizes.switchWidth, sizes.switchHeight)
            .testTag(SWITCH_TAG)
            .clip(MaigoTheme.shapes.pill)
            .background(if (checked) colors.primary else colors.surfaceHigh)
            .maigoFocusRing(interactionSource, MaigoTheme.shapes.pill)
            .then(
                if (onCheckedChange == null) {
                    Modifier
                } else {
                    Modifier.toggleable(
                        value = checked,
                        interactionSource = interactionSource,
                        indication = ripple(),
                        role = Role.Switch,
                        onValueChange = onCheckedChange
                    )
                }
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .offset { IntOffset(thumbX.roundToPx(), 0) }
                .size(sizes.switchThumb)
                .clip(CircleShape)
                .background(if (checked) colors.onPrimary else colors.textSecondary)
        )
    }
}
