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
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import party.maigo.music.core.designsystem.theme.CoverPlaceholder

/**
 * A square cover of [size], clipped to [shape]. The [placeholder] gradient is drawn under the image, so it shows
 * until the image has loaded and stays when it fails or when [model] is null. The image is requested at the size
 * it is displayed at, in pixels. Decorative: it has no content description, the text next to it names the item.
 */
@Composable
fun MaigoCover(model: Any?, placeholder: CoverPlaceholder, shape: Shape, size: Dp, modifier: Modifier = Modifier) {
    val sizePx = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(1) }
    val context = LocalPlatformContext.current
    val request = remember(model, sizePx, context) {
        ImageRequest.Builder(context).data(model).size(sizePx).build()
    }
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
