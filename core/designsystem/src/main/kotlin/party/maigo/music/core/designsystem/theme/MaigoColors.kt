package party.maigo.music.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Color tokens of the « Design Rules » table. Never use a raw color outside this file. */
@Immutable
data class MaigoColors(
    val background: Color = Color(0xFF101824),
    val surface: Color = Color(0xFF182335),
    val surfaceHigh: Color = Color(0xFF1F2C42),
    val divider: Color = Color(0xFF22304A),
    /** Temporary highlight of a settings row reached from the search (validated mockup 9, `.hlr`). */
    val rowHighlight: Color = Color(0xFF2A3A55),
    val text: Color = Color(0xFFE8EEF6),
    val textSecondary: Color = Color(0xFF8FA3BA),
    val label: Color = Color(0xFF9DB8D6),
    val placeholder: Color = Color(0xFF5F738C),
    val primary: Color = Color(0xFF5FB0EA),
    val onPrimary: Color = Color(0xFF0B1420),
    val error: Color = Color(0xFFFF8F8A),
    val errorSurface: Color = Color(0xFF3A1E27),
    val warning: Color = Color(0xFFF5C77A),
    val success: Color = Color(0xFF6FD3A0),
    /** `success` at 18% over `background`: back-online banner. */
    val successSurface: Color = Color(0xFF213A3A),
    /** End of the favorites tile gradient (`primary` to this). The logo's blue, used nowhere else in the UI. */
    val favoritesGradientEnd: Color = Color(0xFF3388BB),
    val scrim: Color = Color(0xFF05090F).copy(alpha = SCRIM_ALPHA)
) {
    private companion object {
        const val SCRIM_ALPHA = 0.72f
    }
}
