package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import party.maigo.music.core.designsystem.theme.MaigoTheme

/**
 * Centered empty or offline state: 40dp `textSecondary` icon, Sora 17sp title, an optional body (14sp
 * `textSecondary`, at most 240dp wide) and an optional primary pill. The action shows only when both
 * [actionLabel] and [onAction] are given.
 */
@Composable
fun MaigoEmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MaigoTheme.spacing.s8)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(MaigoTheme.sizes.emptyIcon),
            tint = MaigoTheme.colors.textSecondary
        )
        Text(
            text = title,
            style = MaigoTheme.typography.titleMedium,
            color = MaigoTheme.colors.text,
            textAlign = TextAlign.Center
        )
        if (body != null) {
            Text(
                text = body,
                style = MaigoTheme.typography.bodyLarge,
                color = MaigoTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = MaigoTheme.sizes.emptyTextMaxWidth)
            )
        }
        if (actionLabel != null && onAction != null) {
            EmptyStateAction(actionLabel, onAction)
        }
    }
}

@Composable
private fun EmptyStateAction(label: String, onClick: () -> Unit) {
    val shape = MaigoTheme.shapes.pill
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = MaigoTheme.sizes.emptyActionHeight)
            .clip(shape)
            .background(MaigoTheme.colors.primary)
            .maigoFocusRing(interactionSource, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = MaigoTheme.sizes.emptyActionHorizontalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaigoTheme.typography.dialogButton, color = MaigoTheme.colors.onPrimary)
    }
}
