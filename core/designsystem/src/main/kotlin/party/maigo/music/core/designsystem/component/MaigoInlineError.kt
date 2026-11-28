package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import party.maigo.music.core.designsystem.R
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

/**
 * Closable error line under a screen title: a 40dp `errorSurface` bar with 12dp radius, the message in `error`
 * 13sp, [actionLabel] in `text` 700 and a close cross (16dp in a 28dp box, 6dp from the end, 8dp gaps). Both actions
 * keep a 48dp touch area, so the layout is 48dp high with the 40dp bar centered (it grows with the text at large
 * font scales). The message is announced politely.
 */
@Composable
fun MaigoInlineError(
    text: String,
    actionLabel: String,
    onAction: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val shape = MaigoTheme.shapes.line
    val actionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sizes.touchTarget)
            .drawBehind {
                val inset = (sizes.touchTarget - sizes.inlineErrorHeight).toPx() / 2
                val bar = Size(size.width, size.height - 2 * inset)
                translate(top = inset) {
                    drawOutline(shape.createOutline(bar, layoutDirection, this), colors.errorSurface)
                }
            }
            .padding(start = sizes.inlineErrorStartPadding),
        horizontalArrangement = Arrangement.spacedBy(MaigoTheme.spacing.s8),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaigoTheme.typography.bodyMedium,
            color = colors.error,
            modifier = Modifier
                .weight(1f)
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
        Text(
            text = actionLabel,
            style = MaigoTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.text,
            maxLines = 1,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(MaigoTheme.shapes.pill)
                .maigoFocusRing(actionSource, MaigoTheme.shapes.pill)
                .clickable(
                    interactionSource = actionSource,
                    indication = ripple(),
                    role = Role.Button,
                    onClick = onAction
                )
        )
        CloseButton(onDismiss)
    }
}

/** 48dp touch area whose 16dp cross sits in a 28dp box 6dp from the end, as in the mockup. */
@Composable
private fun CloseButton(onClick: () -> Unit) {
    val sizes = MaigoTheme.sizes
    val interactionSource = remember { MutableInteractionSource() }
    val description = stringResource(R.string.maigo_close)
    Box(
        modifier = Modifier
            .size(sizes.touchTarget)
            .maigoFocusRing(interactionSource, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = null,
                onClick = onClick
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.CenterEnd
    ) {
        Box(
            modifier = Modifier
                .padding(end = sizes.inlineErrorEndPadding)
                .size(sizes.inlineErrorCloseBox)
                .clip(CircleShape)
                .indication(interactionSource, ripple()),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = MaigoIcons.X,
                contentDescription = null,
                modifier = Modifier.size(sizes.inlineErrorCloseIcon),
                tint = MaigoTheme.colors.textSecondary
            )
        }
    }
}
