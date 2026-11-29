package party.maigo.music.core.designsystem.component

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import party.maigo.music.core.designsystem.R
import party.maigo.music.core.designsystem.theme.LocalAnimationsEnabled
import party.maigo.music.core.designsystem.theme.MaigoTheme

internal const val LOADING_BAR_TAG = "loading-bar"
private val EaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
private const val BAR_SEGMENT = 0.3f
private const val BAR_MILLIS = 1600

/**
 * Thin indeterminate bar (search field 6.3, library list while it loads in the background): 2dp high, 18dp in from
 * both sides, a `primary` segment sliding back and forth (ease-in-out, 1.6s), a still segment at the start when the
 * system « Remove animations » setting is on. Announced « Loading » as an indeterminate progress. It takes no other
 * room than its 2dp: place it over the content (in a `Box`) so it never pushes the layout.
 */
@Composable
fun MaigoLoadingBar(modifier: Modifier = Modifier) {
    val sizes = MaigoTheme.sizes
    val animations = LocalAnimationsEnabled.current
    val loading = stringResource(R.string.maigo_loading)
    BoxWithConstraints(
        modifier = modifier
            .padding(horizontal = sizes.searchBarInset)
            .fillMaxWidth()
            .height(sizes.searchBarHeight)
            .testTag(LOADING_BAR_TAG)
            .semantics {
                contentDescription = loading
                progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
            }
    ) {
        val segment = maxWidth * BAR_SEGMENT
        val travel = maxWidth - segment
        // Read in the layout phase only: the slide moves the segment without recomposing.
        val progress = if (animations) {
            rememberInfiniteTransition(label = "loading-bar").animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(BAR_MILLIS, easing = EaseInOut), RepeatMode.Reverse),
                label = "loading-bar-position"
            )
        } else {
            null
        }
        Box(
            Modifier
                .offset { IntOffset((travel * (progress?.value ?: 0f)).roundToPx(), 0) }
                .width(segment)
                .height(sizes.searchBarHeight)
                .background(MaigoTheme.colors.primary)
        )
    }
}
