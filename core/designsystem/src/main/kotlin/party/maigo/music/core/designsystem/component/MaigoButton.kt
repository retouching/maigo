package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import party.maigo.music.core.designsystem.theme.MaigoTheme

private const val BUSY_ALPHA = 0.7f

/**
 * Filled `primary` pill, 50dp high (44dp when [compact], for dialogs). A disabled button uses the `surface`
 * and `placeholder` colors. While [busy] it shows a spinner before [text] (the caller passes the busy verb),
 * drops to 70% opacity and ignores clicks.
 */
@Composable
fun MaigoPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    compact: Boolean = false
) {
    MaigoFilledButton(
        text = text,
        onClick = onClick,
        background = MaigoTheme.colors.primary,
        contentColor = MaigoTheme.colors.onPrimary,
        modifier = modifier,
        enabled = enabled,
        busy = busy,
        compact = compact
    )
}

/**
 * Filled destructive pill: `errorSurface` background, `error` text. Same sizes, disabled and busy behavior as
 * [MaigoPrimaryButton]. Only for the confirm action of a dialog that asks before erasing data.
 */
@Composable
fun MaigoDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    compact: Boolean = false
) {
    MaigoFilledButton(
        text = text,
        onClick = onClick,
        background = MaigoTheme.colors.errorSurface,
        contentColor = MaigoTheme.colors.error,
        modifier = modifier,
        enabled = enabled,
        busy = busy,
        compact = compact
    )
}

@Composable
private fun MaigoFilledButton(
    text: String,
    onClick: () -> Unit,
    background: Color,
    contentColor: Color,
    modifier: Modifier,
    enabled: Boolean,
    busy: Boolean,
    compact: Boolean
) {
    val colors = MaigoTheme.colors
    val shape = MaigoTheme.shapes.pill
    val interactionSource = remember { MutableInteractionSource() }
    val height = if (compact) MaigoTheme.sizes.dialogButtonHeight else MaigoTheme.sizes.primaryButtonHeight
    val containerColor = if (enabled) background else colors.surface
    val textColor = if (enabled) contentColor else colors.placeholder
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .heightIn(min = height)
            .alpha(if (busy) BUSY_ALPHA else 1f)
            .clip(shape)
            .background(containerColor)
            .maigoFocusRing(interactionSource, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                enabled = enabled && !busy,
                role = Role.Button,
                onClick = onClick
            ),
        horizontalArrangement = Arrangement.spacedBy(MaigoTheme.spacing.s8, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(MaigoTheme.sizes.spinner),
                color = textColor,
                strokeWidth = MaigoTheme.sizes.spinnerStroke,
                trackColor = Color.Transparent
            )
        }
        Text(
            text = text,
            style = if (compact) MaigoTheme.typography.dialogButton else MaigoTheme.typography.button,
            color = textColor
        )
    }
}

/**
 * Borderless pill with `primary` text, for secondary choices such as « Cancel » in dialogs. A [destructive]
 * text button uses `error` text: it offers an action that erases data, which a dialog then confirms.
 */
@Composable
fun MaigoTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false
) {
    val colors = MaigoTheme.colors
    val shape = MaigoTheme.shapes.pill
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .heightIn(min = MaigoTheme.sizes.dialogButtonHeight)
            .clip(shape)
            .maigoFocusRing(interactionSource, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaigoTheme.typography.dialogButton,
            color = when {
                !enabled -> colors.placeholder
                destructive -> colors.error
                else -> colors.primary
            }
        )
    }
}
