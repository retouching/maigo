package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit

/**
 * Gives a one-line text the height of its style's `lineHeight` (scaled with the font scale), whatever font draws
 * it. A style without `lineHeight` leaves the text as is. A fallback font (M PLUS Rounded 1c for Japanese) makes
 * the platform grow the line past `lineHeight`, which pushed the text and the line under it a few dp lower than
 * in the next card. The grown line is centered in the fixed box instead, so the lines under it stay aligned.
 */
@Composable
internal fun Modifier.fixedLineHeight(style: TextStyle): Modifier {
    if (style.lineHeight == TextUnit.Unspecified) return this
    val density = LocalDensity.current
    return height(with(density) { style.lineHeight.toDp() })
        .wrapContentHeight(Alignment.CenterVertically, unbounded = true)
}
