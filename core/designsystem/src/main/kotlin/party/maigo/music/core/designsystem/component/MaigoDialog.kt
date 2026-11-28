package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import party.maigo.music.core.designsystem.theme.MaigoTheme

/**
 * Confirmation that needs an explicit choice: optional centered icon, centered title and body, then the
 * primary action on top and the text action below. Dismissing (back, tap outside) calls [onDismiss].
 * A [destructive] dialog confirms with a [MaigoDestructiveButton] instead of the primary button.
 */
@Composable
fun MaigoDialog(
    title: String,
    body: String,
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = MaigoTheme.colors.warning,
    destructive: Boolean = false,
    confirmModifier: Modifier = Modifier,
    dismissModifier: Modifier = Modifier
) {
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaigoTheme.colors.scrim)
                .pointerInput(Unit) { detectTapGestures { currentOnDismiss() } }
                .padding(MaigoTheme.spacing.s22),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(MaigoTheme.shapes.dialog)
                    .background(MaigoTheme.colors.surface)
                    .verticalScroll(rememberScrollState())
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(
                        horizontal = MaigoTheme.sizes.dialogHorizontalPadding,
                        vertical = MaigoTheme.sizes.dialogVerticalPadding
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(MaigoTheme.sizes.dialogIcon),
                        tint = iconTint
                    )
                    Spacer(Modifier.height(MaigoTheme.spacing.s12))
                }
                Text(
                    text = title,
                    style = MaigoTheme.typography.titleLarge,
                    color = MaigoTheme.colors.text,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(MaigoTheme.spacing.s8))
                Text(
                    text = body,
                    style = MaigoTheme.typography.bodyMedium,
                    color = MaigoTheme.colors.textSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(MaigoTheme.spacing.s22))
                Column(verticalArrangement = Arrangement.spacedBy(MaigoTheme.spacing.s4)) {
                    if (destructive) {
                        MaigoDestructiveButton(
                            text = confirmText,
                            onClick = onConfirm,
                            modifier = confirmModifier,
                            compact = true
                        )
                    } else {
                        MaigoPrimaryButton(
                            text = confirmText,
                            onClick = onConfirm,
                            modifier = confirmModifier,
                            compact = true
                        )
                    }
                    MaigoTextButton(text = dismissText, onClick = onDismiss, modifier = dismissModifier)
                }
            }
        }
    }
}
