package party.maigo.music.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import party.maigo.music.core.designsystem.R as DesignR
import party.maigo.music.core.designsystem.theme.MaigoTheme

/**
 * Flat pull indicator: a `surfaceHigh` disc with a `primary` spinner. It slides down with the pull and is driven
 * from the draw phase, so a pull recomposes nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoxScope.PullIndicator(state: PullToRefreshState, isRefreshing: Boolean, modifier: Modifier = Modifier) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val margin = MaigoTheme.spacing.s8
    val loadingLabel = stringResource(DesignR.string.maigo_loading)
    Box(
        modifier = modifier
            .size(sizes.pullIndicator)
            .graphicsLayer {
                val fraction = state.distanceFraction.coerceIn(0f, 1f)
                translationY = fraction * (size.height + margin.toPx()) - size.height
                alpha = fraction
            }
            .background(colors.surfaceHigh, CircleShape)
            .semantics {
                if (isRefreshing) {
                    contentDescription = loadingLabel
                    progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val spinner = Modifier.size(sizes.pullIndicatorIcon)
        if (isRefreshing) {
            CircularProgressIndicator(
                modifier = spinner,
                color = colors.primary,
                strokeWidth = MaigoTheme.sizes.spinnerStroke,
                trackColor = Color.Transparent
            )
        } else {
            CircularProgressIndicator(
                progress = { state.distanceFraction.coerceIn(0f, 1f) },
                modifier = spinner,
                color = colors.primary,
                strokeWidth = MaigoTheme.sizes.spinnerStroke,
                trackColor = Color.Transparent
            )
        }
    }
}
