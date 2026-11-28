package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

/** Error not tied to a field, placed above the content it concerns. Announced politely. */
@Composable
fun MaigoAlert(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaigoTheme.shapes.alert)
            .background(MaigoTheme.colors.errorSurface)
            .padding(
                horizontal = MaigoTheme.sizes.alertHorizontalPadding,
                vertical = MaigoTheme.sizes.alertVerticalPadding
            )
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(MaigoTheme.spacing.s8),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = MaigoIcons.CircleAlert,
            contentDescription = null,
            modifier = Modifier.size(MaigoTheme.sizes.alertIcon),
            tint = MaigoTheme.colors.error
        )
        Text(text = text, style = MaigoTheme.typography.bodyMedium, color = MaigoTheme.colors.error)
    }
}
