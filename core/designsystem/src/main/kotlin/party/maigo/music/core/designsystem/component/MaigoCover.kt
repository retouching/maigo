package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import coil3.PlatformContext
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import party.maigo.music.core.designsystem.theme.CoverPlaceholder
import party.maigo.music.core.designsystem.theme.LocalAnimationsEnabled

internal const val COVER_FADE_MILLIS = 150

/** Coil's crossfade already skips results served from the memory cache; without [fade] there is no transition. */
private fun coverRequest(context: PlatformContext, model: Any?, sizePx: Int, fade: Boolean): ImageRequest =
    ImageRequest.Builder(context).data(model).size(sizePx).apply {
        if (fade) crossfade(COVER_FADE_MILLIS)
    }.build()

/**
 * A square cover of [size], clipped to [shape]. The [placeholder] gradient is drawn under the image, so it shows
 * until the image has loaded and stays when it fails or when [model] is null. The image is requested at the size
 * it is displayed at, in pixels, and fades in over [COVER_FADE_MILLIS] ms (not when it comes from the memory cache,
 * and not when the system « Remove animations » setting is on). Decorative: it has no content
 * description, the text next to it names the item.
 */
@Composable
fun MaigoCover(model: Any?, placeholder: CoverPlaceholder, shape: Shape, size: Dp, modifier: Modifier = Modifier) {
    val sizePx = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(1) }
    val context = LocalPlatformContext.current
    val fade = LocalAnimationsEnabled.current
    val request = remember(model, sizePx, context, fade) { coverRequest(context, model, sizePx, fade) }
    val gradient = remember(placeholder) { Brush.linearGradient(listOf(placeholder.start, placeholder.end)) }
    Box(modifier = modifier.size(size).clip(shape).background(gradient)) {
        AsyncImage(
            model = request,
            contentDescription = null,
            modifier = Modifier.size(size),
            contentScale = ContentScale.Crop
        )
    }
}
