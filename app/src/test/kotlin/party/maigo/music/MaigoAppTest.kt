package party.maigo.music

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import party.maigo.music.core.designsystem.component.MaigoConnectivityState
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.startup.StartupState

@RunWith(RobolectricTestRunner::class)
class MaigoAppTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun show(state: StartupState, banner: MaigoConnectivityState) {
        composeRule.setContent {
            MaigoTheme {
                MaigoApp(
                    state = state,
                    connectivity = banner,
                    onRetry = {},
                    onReset = {},
                    navigation = { Box(Modifier.fillMaxSize().testTag("nav")) }
                )
            }
        }
    }

    @Test
    fun `the server unreachable banner shows its own text`() {
        show(StartupState.NeedsServer, MaigoConnectivityState.ServerUnreachable)
        composeRule.onNodeWithText("Server unreachable").assertIsDisplayed()
        composeRule.onNodeWithText("Offline").assertDoesNotExist()
    }

    @Test
    fun `the server reachable again banner shows its own text`() {
        show(StartupState.NeedsServer, MaigoConnectivityState.ServerBackOnline)
        composeRule.onNodeWithText("Server reachable again").assertIsDisplayed()
    }

    @Test
    fun `offline banner sits above the navigation when a server exists`() {
        show(StartupState.NeedsServer, MaigoConnectivityState.NoConnection)
        composeRule.onNodeWithText("Offline").assertIsDisplayed()
        val banner = composeRule.onNodeWithText("Offline").getUnclippedBoundsInRoot()
        val nav = composeRule.onNodeWithTag("nav").getUnclippedBoundsInRoot()
        assertEquals(banner.bottom, nav.top)
    }

    @Test
    fun `hidden banner shows no text`() {
        show(StartupState.NeedsServer, MaigoConnectivityState.Hidden)
        composeRule.onNodeWithText("Offline").assertDoesNotExist()
        composeRule.onNodeWithTag("nav").assertExists()
    }

    @Test
    fun `back online banner reads back online`() {
        show(StartupState.NeedsServer, MaigoConnectivityState.BackOnline)
        composeRule.onNodeWithText("Back online").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "fr")
    fun `french banner texts`() {
        show(StartupState.NeedsServer, MaigoConnectivityState.NoConnection)
        composeRule.onNodeWithText("Hors connexion").assertIsDisplayed()
    }

    @Test
    fun `the startup loader has no banner`() {
        show(StartupState.Loading, MaigoConnectivityState.NoConnection)
        composeRule.onNodeWithText("Offline").assertDoesNotExist()
    }

    @Test
    fun `the status bar inset is applied once, above the banner, shown or hidden`() {
        var banner by mutableStateOf(MaigoConnectivityState.NoConnection)
        composeRule.setContent {
            MaigoTheme {
                MaigoApp(
                    state = StartupState.NeedsServer,
                    connectivity = banner,
                    onRetry = {},
                    onReset = {},
                    navigation = {
                        // Like the home: a screen that asks for the status bar inset itself.
                        Box(Modifier.fillMaxSize().statusBarsPadding()) { Box(Modifier.fillMaxSize().testTag("inner")) }
                    }
                )
            }
        }
        val insetPx = STATUS_BAR_PX
        composeRule.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, insetPx, 0, 0))
                .build()
            val root = composeRule.activity.window.decorView
            ViewCompat.dispatchApplyWindowInsets(root, insets)
        }
        composeRule.waitForIdle()
        val inset = with(composeRule.density) { insetPx.toDp() }

        val shown = composeRule.onNodeWithText("Offline").getUnclippedBoundsInRoot()
        assertEquals(inset, shown.top)
        assertEquals(shown.bottom, composeRule.onNodeWithTag("inner").getUnclippedBoundsInRoot().top)

        banner = MaigoConnectivityState.Hidden
        composeRule.waitForIdle()
        assertEquals(inset, composeRule.onNodeWithTag("inner").getUnclippedBoundsInRoot().top)
    }

    private companion object {
        const val STATUS_BAR_PX = 48
    }
}
