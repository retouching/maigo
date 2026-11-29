package party.maigo.music

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import party.maigo.music.core.designsystem.R as DesignR
import party.maigo.music.feature.home.R as HomeR
import party.maigo.music.feature.library.tab.LibraryTags
import party.maigo.music.feature.server.AddServerTags
import party.maigo.music.feature.settings.R as SettingsR
import party.maigo.music.feature.settings.SettingIds
import party.maigo.music.feature.settings.SettingsTags
import party.maigo.music.feature.settings.search.SettingsSearchTags

/**
 * Journeys of the settings against the fake server: the sizes of the cache, clearing it (the pins and the favorite
 * not yet sent stay), the settings search back to the row it found, signing out (the form comes back empty and the
 * database is emptied) and the mark of the server type.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class SettingsJourneyTest : AppJourneyTest() {
    private val settingsList = hasTestTag(SettingsTags.LIST)

    private fun waitForHome() = waitForTag(FakeOpenSubsonicServer.TRACK_TILE_TAG)

    private fun openSettings() {
        composeRule.onNode(hasContentDescription(text(HomeR.string.home_settings))).performClick()
        waitForTag(SettingsTags.LIST)
    }

    private fun row(id: String) = SettingsTags.row(id)

    private fun scrollToRow(id: String) = scrollTo(settingsList, hasTestTag(row(id)))

    /** The confirm button of a dialog: it carries the label of the row that opened it, which is not the row. */
    private fun confirmButton(label: String) = hasText(label) and hasClickAction() and !inTag(SettingsTags.LIST)

    private fun option(label: String) = hasText(label) and hasClickAction()

    /** Pins « Album 001 » from its menu in the library tab. */
    private fun pinFromTheLibrary() {
        openTab(R.string.tab_library)
        waitForSelectedTab(R.string.tab_library)
        waitForText("Album 001")
        composeRule.onNodeWithText("Album 001").longPress()
        waitFor(option(text(DesignR.string.maigo_pin)))
        composeRule.onNode(option(text(DesignR.string.maigo_pin))).performClick()
        waitFor(option(text(DesignR.string.maigo_unpin)))
        closeSheet()
        waitUntilGone(option(text(DesignR.string.maigo_unpin)))
        waitForTag(LibraryTags.PINS)
        openTab(R.string.tab_home)
        waitForHome()
    }

    /** Offline, a favorite of the quick pick tile of « Minuit Doux »: a line waits in the outbox. */
    private fun favoriteOffline() {
        connectivity.setOnline(false)
        composeRule.onNodeWithTag(tile("tr-4")).longPress()
        waitFor(option(text(DesignR.string.maigo_favorite_add)))
        composeRule.onNode(option(text(DesignR.string.maigo_favorite_add))).performClick()
        waitFor(option(text(DesignR.string.maigo_favorite_remove)))
        closeSheet()
        waitUntilGone(option(text(DesignR.string.maigo_favorite_remove)))
        waitUntilTrue { count("outbox") == 1 }
    }

    @Test
    fun theSizesOfTheCacheAreShown() {
        launch()
        waitForHome()
        openSettings()

        listOf(SettingIds.COVERS, SettingIds.DATA, SettingIds.TOTAL).forEach { id ->
            scrollToRow(id)
            // The label, then the size once measured.
            waitUntilTrue { textsOf(row(id)).size >= 2 && textsOf(row(id)).last().isNotBlank() }
        }
    }

    @Test
    fun clearingTheCacheKeepsThePinsAndTheFavoriteNotYetSentAndTheHomeLoadsAgain() {
        launch()
        waitForHome()
        pinFromTheLibrary()
        favoriteOffline()
        assertEquals(1, count("pins"))
        assertTrue(count("albums") > 0)
        fake.resetCalls()
        openSettings()

        scrollToRow(SettingIds.CLEAR_CACHE)
        composeRule.onNodeWithTag(row(SettingIds.CLEAR_CACHE)).performClick()
        waitForText(text(SettingsR.string.settings_clear_cache_title))
        composeRule.onNode(confirmButton(text(SettingsR.string.settings_clear_cache))).performClick()
        waitUntilGone(hasText(text(SettingsR.string.settings_clear_cache_title)))

        waitUntilTrue { count("albums") == 0 }
        assertEquals(1, count("pins"))
        assertEquals(1, count("outbox"))

        back()
        waitUntilGone(hasTestTag(FakeOpenSubsonicServer.TRACK_TILE_TAG))
        connectivity.setOnline(true)

        // The home is loaded again from the server, and the favorite kept is sent after the clearing.
        waitForHome()
        assertTrue(count("albums") > 0)
        waitUntilTrue { fake.callsTo("star") >= 1 }
        assertEquals("tr-4", fake.calls("star").first().id)
        assertEquals(1, count("pins"))
    }

    @Test
    fun theSettingsSearchComesBackToTheRowItFound() {
        launch()
        waitForHome()
        openSettings()

        composeRule.onNode(hasContentDescription(text(SettingsR.string.settings_search))).performClick()
        textField().performTextInput("Version")
        waitForTag(SettingsSearchTags.result(SettingIds.VERSION))
        composeRule.onNodeWithTag(SettingsSearchTags.result(SettingIds.VERSION)).performClick()

        waitForTag(SettingsTags.LIST)
        waitUntilGone(hasTestTag(SettingsSearchTags.RESULTS))
        waitForTag(row(SettingIds.VERSION))
        composeRule.onNodeWithTag(row(SettingIds.VERSION)).assertIsDisplayed()
        // The list went down to the About section and lit its button (the highlight itself is only painted).
        waitFor(hasContentDescription(text(SettingsR.string.settings_about)) and isSelected())

        // One settings page is left on the stack: Back leads to the home, not to a second settings page.
        back()
        waitForHome()
        waitUntilGone(hasTestTag(SettingsTags.LIST))
    }

    @Test
    fun signingOutEmptiesTheDatabaseAndReopensAnEmptyForm() {
        launch()
        waitForHome()
        pinFromTheLibrary()
        keepARecentSearch()
        favoriteOffline()
        assertEquals(1, count("pins"))
        assertEquals(1, count("recent_searches"))
        openSettings()

        scrollToRow(SettingIds.SIGN_OUT)
        composeRule.onNodeWithTag(row(SettingIds.SIGN_OUT)).performClick()
        waitForText(text(SettingsR.string.settings_sign_out_title))
        composeRule.onNode(confirmButton(text(SettingsR.string.settings_sign_out))).performClick()

        waitForTag(AddServerTags.CONNECT)
        listOf(AddServerTags.ADDRESS, AddServerTags.USERNAME, AddServerTags.PASSWORD).forEach { tag ->
            assertEquals("the field $tag is not empty", "", typed(tag))
        }
        assertTrue(!exists(hasTestTag(AddServerTags.FIELD_ERROR)))
        listOf("servers", "pins", "outbox", "recent_searches", "albums", "tracks").forEach { table ->
            assertEquals("the table $table is not empty", 0, count(table))
        }
    }

    @Test
    fun aNavidromeServerShowsTheNavidromeMark() {
        launch()
        waitForHome()
        openSettings()

        waitForTag(SettingsTags.NAVIDROME)
        assertTrue(!exists(hasTestTag(SettingsTags.UNKNOWN)))
    }

    @Test
    fun aServerOfAnotherTypeShowsTheGenericMark() {
        signInAgainAs("airsonic")
        launch()
        waitForHome()
        openSettings()

        waitForTag(SettingsTags.UNKNOWN)
        assertTrue(!exists(hasTestTag(SettingsTags.NAVIDROME)))
    }

    /** A validated search of the search tab, so that a recent search is kept. */
    private fun keepARecentSearch() {
        openTab(R.string.tab_search)
        waitForSelectedTab(R.string.tab_search)
        textField().performTextInput("Vale")
        waitForText("Aster Vale")
        textField().performImeAction()
        waitUntilTrue { count("recent_searches") == 1 }
        openTab(R.string.tab_home)
        waitForHome()
    }

    private fun typed(tag: String): String = composeRule.onNode(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText) and hasAnyAncestor(hasTestTag(tag))
    ).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
}
