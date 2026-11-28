package party.maigo.music.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** The two ends of the gradient shown while a cover loads, or when it has none. */
@Immutable
data class CoverPlaceholder(val start: Color, val end: Color)

private const val HUES = 360
private const val HUE_SHIFT = 40
private const val HASH_MULTIPLIER = -1640531535 // 0x9E3779B1, spreads close keys over the whole circle
private const val HASH_SHIFT = 16
private const val START_SATURATION = 0.5f
private const val START_VALUE = 0.62f
private const val END_SATURATION = 0.6f
private const val END_VALUE = 0.34f

/**
 * A stable placeholder for [key] (a cover or item id): the same key always gives the same hue. This is the only
 * source of these colors. Call it outside composition (in a mapper), never while a list scrolls.
 */
fun coverPlaceholderFor(key: String): CoverPlaceholder {
    val hue = ((key.hashCode() * HASH_MULTIPLIER) ushr HASH_SHIFT) % HUES
    return CoverPlaceholder(
        start = Color.hsv(hue.toFloat(), START_SATURATION, START_VALUE),
        end = Color.hsv(((hue + HUE_SHIFT) % HUES).toFloat(), END_SATURATION, END_VALUE)
    )
}
