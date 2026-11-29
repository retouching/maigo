package party.maigo.music.core.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import party.maigo.music.core.designsystem.theme.LocalAnimationsEnabled
import party.maigo.music.core.designsystem.theme.MaigoTheme

private const val SHIMMER_MILLIS = 1300
private const val STATIC_PHASE = 0.5f
private const val BAND_START = 1f / 3f
private const val BAND_CENTER = 0.5f
private const val BAND_END = 2f / 3f

/**
 * Loading block: `surface` to `surfaceHigh` to `surface`, with the light band sweeping across in 1.3s. The sweep
 * is drawn without recomposition or per-frame allocation. With the system animations off the band stays still in
 * the middle. Size and [shape] come from the caller.
 */
@Composable
fun MaigoSkeleton(modifier: Modifier = Modifier, shape: Shape = RectangleShape) {
    val colors = MaigoTheme.colors
    val stops = remember(colors.surface, colors.surfaceHigh) {
        arrayOf(
            0f to colors.surface,
            BAND_START to colors.surface,
            BAND_CENTER to colors.surfaceHigh,
            BAND_END to colors.surface,
            1f to colors.surface
        )
    }
    val phase = shimmerPhase()
    Box(
        modifier = modifier
            .clip(shape)
            .drawWithCache {
                // One brush, three times the block width, built when the size or colors change. The band is
                // the middle third; each frame only translates it.
                val width = size.width
                val brush = Brush.horizontalGradient(colorStops = stops, startX = -width, endX = 2f * width)
                onDrawBehind {
                    val shift = width * (1f - 2f * phase.value)
                    translate(left = shift) { drawRect(brush, topLeft = Offset(-shift, 0f), size = size) }
                }
            }
    )
}

@Composable
private fun shimmerPhase(): State<Float> {
    if (!LocalAnimationsEnabled.current) return remember { mutableFloatStateOf(STATIC_PHASE) }
    return rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(SHIMMER_MILLIS, easing = LinearEasing), RepeatMode.Restart),
        label = "skeletonPhase"
    )
}
