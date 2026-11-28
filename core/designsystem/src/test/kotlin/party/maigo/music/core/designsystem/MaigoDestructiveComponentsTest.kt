package party.maigo.music.core.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import party.maigo.music.core.designsystem.component.MaigoDestructiveButton
import party.maigo.music.core.designsystem.component.MaigoDialog
import party.maigo.music.core.designsystem.component.MaigoTextButton
import party.maigo.music.core.designsystem.theme.MaigoColors
import party.maigo.music.core.designsystem.theme.MaigoTheme

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MaigoDestructiveComponentsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val colors = MaigoColors()

    private fun pixels(text: String): List<Color> {
        val map = composeRule.onNodeWithText(text).captureToImage().toPixelMap()
        return (0 until map.width).flatMap { x -> (0 until map.height).map { y -> map[x, y] } }
    }

    @Test
    fun `destructive button fills with errorSurface and writes in error`() {
        composeRule.setContent { MaigoTheme { MaigoDestructiveButton("Reset", onClick = {}) } }
        val pixels = pixels("Reset")
        assertTrue(colors.errorSurface in pixels)
        assertTrue(colors.error in pixels)
        assertTrue(colors.primary !in pixels)
    }

    @Test
    fun `destructive button clicks, and ignores clicks when busy or disabled`() {
        var clicks = 0
        composeRule.setContent {
            MaigoTheme {
                Column {
                    MaigoDestructiveButton("Reset", onClick = { clicks++ })
                    MaigoDestructiveButton("Busy", onClick = { clicks++ }, busy = true)
                    MaigoDestructiveButton("Off", onClick = { clicks++ }, enabled = false)
                }
            }
        }
        composeRule.onNodeWithText("Reset").performClick()
        composeRule.onNodeWithText("Busy").assertIsNotEnabled()
        composeRule.onNodeWithText("Off").assertIsNotEnabled()
        assertEquals(1, clicks)
    }

    @Test
    fun `destructive text button writes in error and keeps a 48dp touch target`() {
        var clicks = 0
        composeRule.setContent {
            MaigoTheme { MaigoTextButton("Reset maigo", onClick = { clicks++ }, destructive = true) }
        }
        assertTrue(colors.error in pixels("Reset maigo"))
        assertTrue(colors.primary !in pixels("Reset maigo"))
        val bounds = composeRule.onNodeWithText("Reset maigo").fetchSemanticsNode().touchBoundsInRoot
        assertTrue(bounds.height >= with(composeRule.density) { 48.dp.toPx() })
        composeRule.onNodeWithText("Reset maigo").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun `destructive dialog applies the confirm modifier to the destructive button`() {
        var confirmed = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoDialog(
                    title = "Reset maigo?",
                    body = "Body",
                    confirmText = "Reset",
                    onConfirm = { confirmed++ },
                    dismissText = "Cancel",
                    onDismiss = {},
                    destructive = true,
                    confirmModifier = Modifier.testTag("confirm")
                )
            }
        }
        composeRule.onNodeWithTag("confirm").performClick()
        assertEquals(1, confirmed)
    }

    @Test
    fun `destructive dialog confirms with the destructive button`() {
        var confirmed = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoDialog(
                    title = "Reset maigo?",
                    body = "Body",
                    confirmText = "Reset",
                    onConfirm = { confirmed++ },
                    dismissText = "Cancel",
                    onDismiss = {},
                    destructive = true
                )
            }
        }
        assertTrue(colors.errorSurface in pixels("Reset"))
        composeRule.onNodeWithText("Reset").performClick()
        assertEquals(1, confirmed)
    }
}
