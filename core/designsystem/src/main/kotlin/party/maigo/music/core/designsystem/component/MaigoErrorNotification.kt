package party.maigo.music.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.delay
import party.maigo.music.core.designsystem.R
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.LocalAnimationsEnabled
import party.maigo.music.core.designsystem.theme.MaigoTheme

private const val AUTO_CLOSE_MILLIS = 6_000L
private const val SLIDE_IN_MILLIS = 350
private const val FADE_OUT_MILLIS = 200

/**
 * Error notification block: `errorSurface`, 16dp radius, flat, at least 48dp high (it grows with the text), 10dp
 * margin on each side. Alert icon 16dp, the message in `error` 13sp (announced politely), [actionLabel] in `text`
 * 700 and a close cross (14dp in a 28dp box, 48dp touch area, « Close »). No time bar. Place it through
 * [MaigoNotificationHost], which slides it in and closes it by itself.
 */
@Composable
fun MaigoErrorNotification(
    text: String,
    actionLabel: String,
    onAction: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val actionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = sizes.notificationMargin)
            .clip(MaigoTheme.shapes.alert)
            .background(colors.errorSurface)
            .heightIn(min = sizes.notificationMinHeight)
            .padding(start = sizes.notificationStartPadding),
        horizontalArrangement = Arrangement.spacedBy(MaigoTheme.spacing.s8),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = MaigoIcons.CircleAlert,
            contentDescription = null,
            modifier = Modifier.size(sizes.alertIcon),
            tint = colors.error
        )
        Text(
            text = text,
            style = MaigoTheme.typography.bodyMedium,
            color = colors.error,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = MaigoTheme.spacing.s8)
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
        NotificationCloseButton(onDismiss)
    }
}

@Composable
private fun NotificationCloseButton(onClick: () -> Unit) {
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
                onClick = onClick
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(sizes.notificationCloseBox)
                .clip(CircleShape)
                .indication(interactionSource, ripple()),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = MaigoIcons.X,
                contentDescription = null,
                modifier = Modifier.size(sizes.notificationCloseIcon),
                tint = MaigoTheme.colors.textSecondary
            )
        }
    }
}

/**
 * Overlay that shows a [MaigoErrorNotification] at the top while [visible]. It slides in from the top (-70dp to 0
 * with a fade, 350ms, decelerating; instant without animations) and calls [onDismiss] after 6s, or after the delay
 * the accessibility manager recommends when that is longer. The timer restarts when [text] changes.
 *
 * Place the host as a sibling over the content inside a `Box`: it then takes no room in the layout. Anywhere else it
 * takes the height of the notification. The caller sets [modifier] to put it below the status bar and the
 * connectivity banner. While the notification slides out, the host keeps the last non-blank [text], so a caller
 * may blank the text on dismiss.
 */
@Composable
fun MaigoNotificationHost(
    visible: Boolean,
    text: String,
    actionLabel: String,
    onAction: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animated = LocalAnimationsEnabled.current
    val slide = with(LocalDensity.current) { MaigoTheme.sizes.notificationSlide.roundToPx() }
    val enter = remember(animated, slide) {
        if (animated) {
            slideInVertically(tween(SLIDE_IN_MILLIS, easing = LinearOutSlowInEasing)) { -slide } +
                fadeIn(tween(SLIDE_IN_MILLIS, easing = LinearOutSlowInEasing))
        } else {
            EnterTransition.None
        }
    }
    val exit = remember(animated, slide) {
        if (animated) {
            slideOutVertically(tween(FADE_OUT_MILLIS)) { -slide } + fadeOut(tween(FADE_OUT_MILLIS))
        } else {
            ExitTransition.None
        }
    }
    val last = remember { LastText(text) }
    val shownText = text.ifBlank { last.value }
    SideEffect { last.value = shownText }
    val accessibility = LocalAccessibilityManager.current
    val currentDismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(visible, text) {
        if (visible) {
            val timeout = accessibility?.calculateRecommendedTimeoutMillis(
                AUTO_CLOSE_MILLIS,
                containsIcons = true,
                containsText = true,
                containsControls = true
            ) ?: AUTO_CLOSE_MILLIS
            delay(maxOf(timeout, AUTO_CLOSE_MILLIS))
            currentDismiss()
        }
    }
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            visible = visible,
            enter = enter,
            exit = exit
        ) {
            MaigoErrorNotification(shownText, actionLabel, onAction, onDismiss)
        }
    }
}

private class LastText(var value: String)
