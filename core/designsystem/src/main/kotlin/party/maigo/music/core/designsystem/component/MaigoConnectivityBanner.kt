package party.maigo.music.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

private class LastShown(var state: MaigoConnectivityState)

/**
 * Strip at the top of the screen: 26dp high, centered 16dp icon and 12sp 500 text. [MaigoConnectivityState.Offline]
 * is `surfaceHigh` / `textSecondary`, [MaigoConnectivityState.BackOnline] is `successSurface` / `success`. It
 * expands and collapses in height (instantly when the system animations are off) and keeps the last texts while
 * collapsing. Announced politely.
 */
@Composable
fun MaigoConnectivityBanner(
    state: MaigoConnectivityState,
    offlineText: String,
    backOnlineText: String,
    modifier: Modifier = Modifier
) {
    val animated = rememberAnimationsEnabled()
    val last = remember { LastShown(MaigoConnectivityState.Offline) }
    val shown = if (state == MaigoConnectivityState.Hidden) last.state else state
    SideEffect { last.state = shown }
    val colors = MaigoTheme.colors
    val offline = shown == MaigoConnectivityState.Offline
    AnimatedVisibility(
        visible = state != MaigoConnectivityState.Hidden,
        modifier = modifier,
        enter = if (animated) expandVertically() else expandVertically(snap()),
        exit = if (animated) shrinkVertically() else shrinkVertically(snap())
    ) {
        val contentColor = if (offline) colors.textSecondary else colors.success
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = MaigoTheme.sizes.bannerHeight)
                .background(if (offline) colors.surfaceHigh else colors.successSurface)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(MaigoTheme.sizes.bannerGap, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (offline) MaigoIcons.WifiOff else MaigoIcons.Check,
                contentDescription = null,
                modifier = Modifier.size(MaigoTheme.sizes.bannerIcon),
                tint = contentColor
            )
            Text(
                text = if (offline) offlineText else backOnlineText,
                style = MaigoTheme.typography.banner,
                color = contentColor
            )
        }
    }
}
