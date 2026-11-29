package party.maigo.music.feature.settings

import android.content.Intent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import party.maigo.music.core.designsystem.theme.MaigoColors
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.settings.ServerBrand
import party.maigo.music.core.model.settings.SettingsServer
import party.maigo.music.feature.settings.fakes.SettingsFixtures

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h2000dp")
class SettingsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val actions = mutableListOf<SettingsAction>()
    private val opened = mutableListOf<String>()
    private val current = mutableStateOf(SettingsUiState())
    private val onScreen = mutableStateOf(true)

    private fun loaded(server: SettingsServer = SettingsFixtures.server()) = SettingsUiState(
        server = server.toUi(),
        storage = StorageUi(184_000_000L, 42_000_000L),
        version = "0.4.0",
        versionCode = 12
    )

    private fun show(state: SettingsUiState) {
        current.value = state
        composeRule.setContent {
            // Like a back stack entry: the page's saved state (the list position) outlives its composition.
            val saved = rememberSaveableStateHolder()
            MaigoTheme {
                if (onScreen.value) {
                    saved.SaveableStateProvider("settings") {
                        SettingsScreen(
                            state = current.value,
                            onAction = { actions += it },
                            onBack = { opened += "back" },
                            onOpenSearch = { opened += "search" },
                            onOpenLicenses = { opened += "licenses" },
                            onOpenSourceCode = { opened += "source" }
                        )
                    }
                }
            }
        }
    }

    private fun scrollTo(text: String) {
        composeRule.onNodeWithTag(SettingsTags.LIST).performScrollToNode(hasText(text))
    }

    @Test
    fun `9_1 the server section shows the account header and the connection rows`() {
        show(loaded())
        composeRule.onNodeWithText("Server").assertIsDisplayed()
        composeRule.onNodeWithText("Salon").assertIsDisplayed()
        composeRule.onNodeWithText("Navidrome 0.58, alice").assertIsDisplayed()
        composeRule.onNodeWithText("Connection").assertIsDisplayed()
        composeRule.onNodeWithText("Address").assertIsDisplayed()
        composeRule.onNodeWithText("https://musique.example.org").assertIsDisplayed()
        composeRule.onNodeWithText("Type and version").assertIsDisplayed()
        composeRule.onNodeWithText("Navidrome 0.58").assertIsDisplayed()
        composeRule.onNodeWithText("User").assertIsDisplayed()
        composeRule.onNodeWithText("alice").assertIsDisplayed()
        val signOut = composeRule.onNodeWithText("Sign out").fetchSemanticsNode()
        assertEquals("Destructive action", signOut.config.getOrNull(SemanticsProperties.StateDescription))
        composeRule.onNodeWithContentDescription("Server").assertIsSelected()
        composeRule.onNodeWithContentDescription("Storage").assertIsNotSelected()
        composeRule.onNodeWithContentDescription("Search settings").performClick()
        assertEquals(listOf("search"), opened)
    }

    @Test
    fun `9_1b each brand gets its own mark, an unknown type the server icon`() {
        val marks = mapOf(
            ServerBrand.Navidrome to SettingsTags.NAVIDROME,
            ServerBrand.Subsonic to SettingsTags.SUBSONIC,
            ServerBrand.Gonic to SettingsTags.GONIC,
            ServerBrand.Unknown to SettingsTags.UNKNOWN
        )
        show(loaded())
        marks.forEach { (brand, tag) ->
            val typeLabel = if (brand == ServerBrand.Unknown) "airsonic" else null
            current.value = loaded(SettingsFixtures.server(brand, typeLabel = typeLabel))
            composeRule.waitForIdle()
            marks.values.forEach { other ->
                val nodes = composeRule.onAllNodes(hasTestTag(other), useUnmergedTree = true)
                    .fetchSemanticsNodes()
                assertEquals("$brand: $other", if (other == tag) 1 else 0, nodes.size)
            }
        }
        composeRule.onNodeWithText("Airsonic 0.58, alice").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-w360dp-h2000dp-xxhdpi")
    fun `the Navidrome mark is drawn as is, 32dp, its blue ring around a white disc`() {
        show(loaded())
        val node = composeRule.onNodeWithTag(SettingsTags.NAVIDROME, useUnmergedTree = true)
        val bounds = node.getBoundsInRoot()
        assertEquals(32f, (bounds.right - bounds.left).value, 0.5f)
        val pixels = node.captureToImage().toPixelMap()

        // Sampled right of the centre, in logo units (the logo is 512 units wide): the black hub ring (19), the
        // white disc (55), the blue face (115) and the black outer ring (250).
        fun at(units: Int) = pixels[pixels.width / 2 + pixels.width * units / 512, pixels.height / 2]
        assertClose(Color.Black, at(19))
        assertClose(Color.White, at(55))
        assertClose(Color(0xFF0084FF), at(115))
        assertClose(Color.Black, at(250))
    }

    private fun assertClose(expected: Color, actual: Color) {
        val close = abs(expected.red - actual.red) < 0.12f &&
            abs(expected.green - actual.green) < 0.12f &&
            abs(expected.blue - actual.blue) < 0.12f
        assertTrue("expected $expected, got $actual", close)
    }

    @Test
    fun `blank credentials hide the address and user rows`() {
        show(loaded(SettingsFixtures.server(address = "", username = "")))
        composeRule.onNodeWithText("Address").assertDoesNotExist()
        composeRule.onNodeWithText("User").assertDoesNotExist()
        composeRule.onNodeWithText("Type and version").assertIsDisplayed()
        // The type and version under its row, and as the whole line of the header (no username to add).
        assertEquals(2, composeRule.onAllNodes(hasText("Navidrome 0.58")).fetchSemanticsNodes().size)
    }

    @Test
    fun `9_2 the storage section shows the sizes, the total in bold, and the note`() {
        show(loaded())
        scrollTo("Clear cache")
        composeRule.onNodeWithText("Storage").assertIsDisplayed()
        composeRule.onNodeWithText("Covers").assertIsDisplayed()
        composeRule.onNodeWithText("184 MB").assertIsDisplayed()
        composeRule.onNodeWithText("42 MB").assertIsDisplayed()
        composeRule.onNodeWithText("Total").assertIsDisplayed()
        composeRule.onNodeWithText("226 MB").assertIsDisplayed()
        composeRule.onNodeWithText("The cache keeps covers and pages already opened, for offline use.")
            .assertIsDisplayed()
    }

    @Test
    fun `unknown sizes show no value`() {
        show(loaded().copy(storage = StorageUi()))
        scrollTo("Clear cache")
        composeRule.onNodeWithText("Total").assertIsDisplayed()
        composeRule.onNodeWithText("MB", substring = true).assertDoesNotExist()
    }

    @Test
    fun `9_3 the about section shows the logo, the version, the licenses and the independence line`() {
        show(loaded())
        scrollTo("Source code")
        composeRule.onNodeWithTag(SettingsTags.ABOUT_LOGO).assertIsDisplayed()
        composeRule.onNodeWithText("maigo").assertIsDisplayed()
        composeRule.onNodeWithText("0.4.0 (12)").assertIsDisplayed()
        composeRule.onNodeWithText("Apache 2.0").assertIsDisplayed()
        composeRule.onNodeWithText(
            "maigo is an independent client, not affiliated with or endorsed by the Navidrome, Subsonic or Gonic " +
                "projects."
        ).assertIsDisplayed()
        composeRule.onNodeWithText("telemetry", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("Open source licenses").performClick()
        composeRule.onNodeWithText("Source code").performClick()
        assertEquals(listOf("licenses", "source"), opened)
    }

    @Test
    fun `9_6 sign out asks first, the destructive button above Cancel`() {
        show(loaded())
        composeRule.onNodeWithText("Sign out").performClick()
        assertEquals(listOf<SettingsAction>(SettingsAction.RequestSignOut), actions)
        current.value = loaded().copy(dialog = SettingsDialog.SignOut)
        composeRule.onNodeWithText("Sign out?").assertIsDisplayed()
        composeRule.onNodeWithText("The cache and the data saved on the device will be erased.").assertIsDisplayed()
        val buttons = composeRule.onAllNodes(hasText("Sign out"))
        val confirm = buttons[buttons.fetchSemanticsNodes().size - 1].getBoundsInRoot()
        val cancel = composeRule.onNodeWithText("Cancel").getBoundsInRoot()
        assertTrue(confirm.bottom <= cancel.top)
        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals(SettingsAction.DismissDialog, actions.last())
    }

    @Test
    fun `9_6 confirming the sign-out sends the confirmation`() {
        show(loaded().copy(dialog = SettingsDialog.SignOut))
        composeRule.onAllNodes(hasText("Sign out")).onLastClick()
        assertEquals(SettingsAction.ConfirmDialog, actions.last())
    }

    @Test
    fun `9_7 clearing the cache asks first with what stays`() {
        show(loaded())
        scrollTo("Clear cache")
        composeRule.onNodeWithText("Clear cache").performClick()
        assertEquals(SettingsAction.RequestClearCache, actions.last())
        current.value = loaded().copy(dialog = SettingsDialog.ClearCache)
        composeRule.onNodeWithText("Clear the cache?").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Covers and pages saved on the device will be erased. The server, pinned items and pending favorites stay."
        ).assertIsDisplayed()
        composeRule.onAllNodes(hasText("Clear cache")).onLastClick()
        assertEquals(SettingsAction.ConfirmDialog, actions.last())
    }

    @Test
    fun `a failed clearing shows the notification with a retry`() {
        show(loaded().copy(error = SettingsError.ClearCache))
        composeRule.onNodeWithTag(SettingsTags.ERROR).assertExists()
        composeRule.onNodeWithText("Clearing the cache failed").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()
        assertEquals(SettingsAction.RetryError, actions.last())
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp")
    fun `a jump button scrolls to its section and lights it`() {
        show(loaded())
        composeRule.onNodeWithContentDescription("Storage").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Storage").assertIsSelected()
        composeRule.onNodeWithContentDescription("Server").assertIsNotSelected()
        composeRule.onNodeWithText("Covers").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("About").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("About").assertIsSelected()
        composeRule.onNodeWithText("Source code").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp")
    fun `9_4c a focused row is reached and its section lit in the jump row`() {
        show(loaded())
        current.value = loaded().copy(focus = SettingIds.CLEAR_CACHE, focusKey = 1)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Clear cache").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Storage").assertIsSelected()
        composeRule.onNodeWithContentDescription("Server").assertIsNotSelected()
    }

    @Test
    fun `9_4c the focused row is lit for about a second`() {
        composeRule.mainClock.autoAdvance = false
        show(loaded().copy(focus = SettingIds.USER, focusKey = 1))
        composeRule.mainClock.advanceTimeBy(700)
        val lit = composeRule.onNodeWithTag(SettingsTags.row(SettingIds.USER), useUnmergedTree = true)
            .captureToImage().toPixelMap()
        assertClose(MaigoColors().rowHighlight, lit[lit.width - 4, lit.height / 2])
        composeRule.mainClock.advanceTimeBy(2_000)
        val after = composeRule.onNodeWithTag(SettingsTags.row(SettingIds.USER), useUnmergedTree = true)
            .captureToImage().toPixelMap()
        assertClose(MaigoColors().surface, after[after.width - 4, after.height / 2])
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp")
    fun `a shown focus is reported once its highlight ran, and the page does not come back to it`() {
        show(loaded())
        current.value = loaded().copy(focus = SettingIds.CLEAR_CACHE, focusKey = 1)
        composeRule.waitForIdle()
        assertTrue(actions.none { it is SettingsAction.FocusShown })
        composeRule.mainClock.advanceTimeBy(2_000)
        assertEquals(SettingsAction.FocusShown(1), actions.last())
        // Back from the licenses: the page leaves the composition and comes back with the focus forgotten.
        composeRule.onNodeWithTag(SettingsTags.LIST).performScrollToNode(hasText("Salon"))
        onScreen.value = false
        composeRule.waitForIdle()
        current.value = loaded().copy(focusKey = 1)
        onScreen.value = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Salon").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Server").assertIsSelected()
        assertEquals(1, actions.count { it is SettingsAction.FocusShown })
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp")
    fun `an unknown focus scrolls nowhere and is still reported shown`() {
        show(loaded().copy(focus = "nope", focusKey = 1))
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(2_000)
        assertEquals(SettingsAction.FocusShown(1), actions.last())
        composeRule.onNodeWithText("Salon").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Server").assertIsSelected()
    }

    @Test
    fun `a page that leaves before the highlight ends still reports the focus shown`() {
        show(loaded().copy(focus = SettingIds.USER, focusKey = 3))
        composeRule.waitForIdle()
        assertTrue(actions.none { it is SettingsAction.FocusShown })
        onScreen.value = false
        composeRule.waitForIdle()
        assertEquals(SettingsAction.FocusShown(3), actions.last())
    }

    @Test
    fun `on a tall screen the tapped section is lit even when its title cannot reach the top`() {
        show(loaded())
        composeRule.onNodeWithContentDescription("Storage").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Storage").assertIsSelected()
        composeRule.onNodeWithContentDescription("About").assertIsNotSelected()
        composeRule.onNodeWithContentDescription("About").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("About").assertIsSelected()
        composeRule.onNodeWithContentDescription("Server").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Server").assertIsSelected()
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `the page speaks French`() {
        show(loaded())
        composeRule.onNodeWithText("Serveur").assertIsDisplayed()
        composeRule.onNodeWithText("Se déconnecter").assertIsDisplayed()
        scrollTo("Code source")
        composeRule.onNodeWithText("Vider le cache").assertIsDisplayed()
        composeRule.onNodeWithText(
            "maigo est un client indépendant, sans lien avec les projets Navidrome, Subsonic et Gonic ni approuvé " +
                "par eux."
        ).assertIsDisplayed()
    }

    @Test
    fun `the source code opens in the browser, only when asked`() {
        val app = RuntimeEnvironment.getApplication()
        assertEquals(null, shadowOf(app).nextStartedActivity)
        openSourceCode(app)
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://github.com/retouching/maigo", intent.dataString)
    }

    private fun SemanticsNodeInteractionCollection.onLastClick() {
        val count = fetchSemanticsNodes().size
        get(count - 1).performClick()
    }
}
