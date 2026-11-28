package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import party.maigo.music.core.designsystem.R
import party.maigo.music.core.designsystem.theme.MaigoTheme

private const val BAR_DELAY_MILLIS = 400L

/**
 * In-app twin of the system splash: `background` and the brand icon. The indeterminate bar under the icon only
 * appears once startup lasts longer than [barDelayMillis], so it never flashes on a normal start.
 */
@Composable
fun MaigoStartupLoader(modifier: Modifier = Modifier, barDelayMillis: Long = BAR_DELAY_MILLIS) {
    var showBar by remember { mutableStateOf(false) }
    LaunchedEffect(barDelayMillis) {
        delay(barDelayMillis)
        showBar = true
    }
    Box(
        modifier = modifier.fillMaxSize().background(MaigoTheme.colors.background),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.ic_maigo),
            contentDescription = null,
            modifier = Modifier.size(MaigoTheme.sizes.splashIcon)
        )
        if (showBar) {
            val loadingLabel = stringResource(R.string.maigo_loading)
            LinearProgressIndicator(
                modifier = Modifier
                    .semantics { contentDescription = loadingLabel }
                    .offset(
                        y = MaigoTheme.sizes.splashIcon / 2 +
                            MaigoTheme.sizes.loaderBarGap +
                            MaigoTheme.sizes.loaderBarHeight / 2
                    )
                    .size(MaigoTheme.sizes.loaderBarWidth, MaigoTheme.sizes.loaderBarHeight),
                color = MaigoTheme.colors.primary,
                trackColor = MaigoTheme.colors.surface,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp
            )
        }
    }
}
