package party.maigo.music.core.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import party.maigo.music.core.designsystem.component.MaigoAlert
import party.maigo.music.core.designsystem.component.MaigoDialog
import party.maigo.music.core.designsystem.component.MaigoInlineStatus
import party.maigo.music.core.designsystem.component.MaigoPasswordVisibilityButton
import party.maigo.music.core.designsystem.component.MaigoPrimaryButton
import party.maigo.music.core.designsystem.component.MaigoTabs
import party.maigo.music.core.designsystem.component.MaigoTextButton
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

@RunWith(RobolectricTestRunner::class)
class MaigoComponentsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `primary button clicks when enabled`() {
        var clicks = 0
        composeRule.setContent { MaigoTheme { MaigoPrimaryButton("Connect", onClick = { clicks++ }) } }
        composeRule.onNodeWithText("Connect").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun `disabled and busy buttons ignore clicks`() {
        composeRule.setContent {
            MaigoTheme {
                MaigoPrimaryButton("Off", onClick = {}, enabled = false)
                MaigoPrimaryButton("Connecting", onClick = {}, busy = true)
            }
        }
        composeRule.onNodeWithText("Off").assertIsNotEnabled()
        composeRule.onNodeWithText("Connecting").assertIsNotEnabled()
    }

    @Test
    fun `tabs report the selected index`() {
        var selected = -1
        composeRule.setContent {
            MaigoTheme {
                MaigoTabs(persistentListOf("Subsonic", "Jellyfin"), selectedIndex = 0, onSelect = { selected = it })
            }
        }
        composeRule.onNodeWithText("Subsonic").assertIsSelected()
        composeRule.onNodeWithText("Jellyfin").performClick()
        assertEquals(1, selected)
    }

    @Test
    fun `alert is announced politely`() {
        composeRule.setContent { MaigoTheme { MaigoAlert("Server unreachable.") } }
        val node = composeRule.onNodeWithText("Server unreachable.").fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, node.config.getOrNull(SemanticsProperties.LiveRegion))
    }

    @Test
    fun `dialog applies the confirm and dismiss modifiers to its buttons`() {
        var confirmed = 0
        var dismissed = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoDialog(
                    title = "Title",
                    body = "Body",
                    confirmText = "Continue",
                    onConfirm = { confirmed++ },
                    dismissText = "Cancel",
                    onDismiss = { dismissed++ },
                    confirmModifier = Modifier.testTag("confirm"),
                    dismissModifier = Modifier.testTag("dismiss")
                )
            }
        }
        composeRule.onNodeWithTag("confirm").performClick()
        composeRule.onNodeWithTag("dismiss").performClick()
        assertEquals(1, confirmed)
        assertEquals(1, dismissed)
    }

    @Test
    fun `dialog routes confirm and dismiss`() {
        var confirmed = 0
        var dismissed = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoDialog(
                    title = "Unencrypted connection",
                    body = "Body",
                    confirmText = "Continue",
                    onConfirm = { confirmed++ },
                    dismissText = "Cancel",
                    onDismiss = { dismissed++ },
                    icon = MaigoIcons.LockOpen
                )
            }
        }
        composeRule.onNodeWithText("Unencrypted connection").assertExists()
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals(1, confirmed)
        assertEquals(1, dismissed)
    }

    @Test
    fun `touch targets are at least 48dp`() {
        composeRule.setContent {
            MaigoTheme {
                Column {
                    MaigoPrimaryButton("Continue", onClick = {}, compact = true)
                    MaigoTextButton("Cancel", onClick = {})
                    MaigoTabs(persistentListOf("Subsonic"), selectedIndex = 0, onSelect = {})
                    MaigoPasswordVisibilityButton(visible = false, onToggle = {})
                }
            }
        }
        val minimum = with(composeRule.density) { 48.dp.toPx() }
        listOf(
            composeRule.onNodeWithText("Continue"),
            composeRule.onNodeWithText("Cancel"),
            composeRule.onNodeWithText("Subsonic"),
            composeRule.onNodeWithContentDescription("Show password")
        ).forEach {
            val bounds = it.fetchSemanticsNode().touchBoundsInRoot
            assertTrue("touch height ${bounds.height}", bounds.height >= minimum)
        }
        composeRule.onNodeWithContentDescription("Show password").assertTouchWidthIsEqualTo(48.dp)
    }

    @Test
    fun `locked eye button is disabled`() {
        composeRule.setContent {
            MaigoTheme { MaigoPasswordVisibilityButton(visible = false, onToggle = {}, enabled = false) }
        }
        composeRule.onNodeWithContentDescription("Show password").assertIsNotEnabled()
    }

    @Test
    fun `tapping the scrim dismisses the dialog`() {
        var dismissed = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoDialog(
                    title = "Title",
                    body = "Body",
                    confirmText = "Continue",
                    onConfirm = {},
                    dismissText = "Cancel",
                    onDismiss = { dismissed++ }
                )
            }
        }
        composeRule.onNode(isDialog()).performTouchInput { click(Offset(2f, 2f)) }
        assertEquals(1, dismissed)
    }

    @Test
    fun `inline status is announced politely`() {
        composeRule.setContent { MaigoTheme { MaigoInlineStatus("Connected") } }
        val node = composeRule.onNodeWithText("Connected").fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, node.config.getOrNull(SemanticsProperties.LiveRegion))
    }
}
