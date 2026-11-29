package party.maigo.music.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import party.maigo.music.core.designsystem.theme.MaigoTheme

const val BRAND_LOGO_TAG = "brand-logo"

/**
 * A server brand logo from a bitmap resource ([logo], kept unmodified in `drawable-nodpi`), drawn as is inside the
 * [MaigoAccountHeader] mark slot: fitted in 32dp (`brandMarkMax`), never tinted. Coil decodes it off the main thread,
 * downsampled to the displayed size, so the composition never decodes a bitmap. Decorative: the line next to it names
 * the server type.
 */
@Composable
fun MaigoBrandLogo(@DrawableRes logo: Int, modifier: Modifier = Modifier) {
    val size = MaigoTheme.sizes.brandMarkMax
    val sizePx = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(1) }
    val context = LocalPlatformContext.current
    val request = remember(logo, sizePx, context) {
        ImageRequest.Builder(context).data(logo).size(sizePx).build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        modifier = modifier.size(size).testTag(BRAND_LOGO_TAG),
        contentScale = ContentScale.Fit
    )
}
