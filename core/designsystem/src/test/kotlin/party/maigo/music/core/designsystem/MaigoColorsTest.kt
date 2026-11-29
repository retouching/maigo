package party.maigo.music.core.designsystem

import androidx.compose.ui.graphics.Color
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import party.maigo.music.core.designsystem.theme.MaigoColors

class MaigoColorsTest {
    private val colors = MaigoColors()

    @Test
    fun `every token matches the Design Rules table`() {
        assertEquals(Color(0xFF101824), colors.background)
        assertEquals(Color(0xFF182335), colors.surface)
        assertEquals(Color(0xFF1F2C42), colors.surfaceHigh)
        assertEquals(Color(0xFF22304A), colors.divider)
        assertEquals(Color(0xFF2A3A55), colors.rowHighlight)
        assertEquals(Color(0xFFE8EEF6), colors.text)
        assertEquals(Color(0xFF8FA3BA), colors.textSecondary)
        assertEquals(Color(0xFF9DB8D6), colors.label)
        assertEquals(Color(0xFF5F738C), colors.placeholder)
        assertEquals(Color(0xFF5FB0EA), colors.primary)
        assertEquals(Color(0xFF0B1420), colors.onPrimary)
        assertEquals(Color(0xFFFF8F8A), colors.error)
        assertEquals(Color(0xFF3A1E27), colors.errorSurface)
        assertEquals(Color(0xFFF5C77A), colors.warning)
        assertEquals(Color(0xFF6FD3A0), colors.success)
        assertEquals(Color(0xFF213A3A), colors.successSurface)
        assertEquals(Color(0xFF3388BB), colors.favoritesGradientEnd)
    }

    @Test
    fun `scrim is 05090F at 72 percent`() {
        assertEquals(Color(0xFF05090F).copy(alpha = 0.72f), colors.scrim)
    }
}
