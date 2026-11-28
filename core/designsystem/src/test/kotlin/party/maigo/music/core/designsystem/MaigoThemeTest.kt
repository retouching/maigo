package party.maigo.music.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import party.maigo.music.core.designsystem.theme.MaigoTheme

@RunWith(RobolectricTestRunner::class)
class MaigoThemeTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `material scheme maps the tokens and stays flat`() {
        lateinit var scheme: androidx.compose.material3.ColorScheme
        composeRule.setContent {
            MaigoTheme { scheme = MaterialTheme.colorScheme }
        }
        composeRule.waitForIdle()
        assertEquals(Color.Transparent, scheme.surfaceTint)
        assertEquals(Color(0xFF5FB0EA), scheme.primary)
        assertEquals(Color(0xFF101824), scheme.background)
        assertEquals(Color(0xFF182335), scheme.surface)
    }

    @Test
    fun `titles use Sora and body text uses Outfit`() {
        lateinit var typography: party.maigo.music.core.designsystem.theme.MaigoTypography
        composeRule.setContent {
            MaigoTheme { typography = MaigoTheme.typography }
        }
        composeRule.waitForIdle()
        val titles = listOf(typography.displaySmall, typography.headlineSmall, typography.titleLarge)
        titles.forEach { assertEquals(typography.soraFamily, it.fontFamily) }
        val others = listOf(
            typography.button,
            typography.dialogButton,
            typography.bodyLarge,
            typography.bodyMedium,
            typography.bodySmall,
            typography.labelLarge,
            typography.labelSmall
        )
        others.forEach { assertEquals(typography.outfitFamily, it.fontFamily) }
        assertNotEquals(typography.soraFamily, typography.outfitFamily)
    }

    @Test
    fun `sizes follow the Design Rules table`() {
        lateinit var typography: party.maigo.music.core.designsystem.theme.MaigoTypography
        composeRule.setContent {
            MaigoTheme { typography = MaigoTheme.typography }
        }
        composeRule.waitForIdle()
        assertEquals(26f, typography.displaySmall.fontSize.value, 0f)
        assertEquals(22f, typography.headlineSmall.fontSize.value, 0f)
        assertEquals(19f, typography.titleLarge.fontSize.value, 0f)
        assertEquals(15f, typography.button.fontSize.value, 0f)
        assertEquals(14f, typography.bodyLarge.fontSize.value, 0f)
        assertEquals(13f, typography.bodyMedium.fontSize.value, 0f)
        assertEquals(12f, typography.bodySmall.fontSize.value, 0f)
        assertEquals(11f, typography.labelSmall.fontSize.value, 0f)
        assertEquals(-0.2f, typography.headlineSmall.letterSpacing.value, 0f)
    }
}
