package party.maigo.music

import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import party.maigo.music.feature.library.R as LibraryR
import party.maigo.music.feature.library.detail.DetailTags
import party.maigo.music.feature.server.AddServerTags

/**
 * Journeys of the error notification against the fake server: a failed refresh of a cached page slides a
 * notification over it without moving the page, it closes by itself and « Retry » asks again; offline there is none;
 * a refused account on a page opens the add-server form again.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class ErrorNotificationJourneyTest : AppJourneyTest() {
    private val getAlbum = "getAlbum"
    private val getAlbumPath = "/rest/getAlbum.view"
    private val notification = hasTestTag(DetailTags.REFRESH_ERROR)
    private val albumList = hasTestTag(DetailTags.LIST)

    private fun waitForHome() = waitForTag(FakeOpenSubsonicServer.TRACK_TILE_TAG)

    /** The album page of « Les Heures Bleues », fetched and cached while the server answers. */
    private fun openCachedAlbum() {
        launch()
        waitForHome()
        openAlbum("al-3", "Les Heures Bleues")
        waitForText("Minuit Doux")
        waitUntilTrue { fake.callsTo(getAlbum) >= 1 }
        composeRule.waitForIdle()
    }

    private fun typed(tag: String): String = composeRule.onNode(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText) and hasAnyAncestor(hasTestTag(tag))
    ).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

    @Test
    fun aFailedRefreshSlidesOverTheCachedPageWithoutMovingItThenClosesByItself() {
        openCachedAlbum()
        val listTop = composeRule.onNodeWithTag(DetailTags.LIST).getBoundsInRoot().top
        val titleTopPx = composeRule.onNodeWithText("Minuit Doux").fetchSemanticsNode().boundsInRoot.top
        fake.errorFor[getAlbumPath] = CODE_SERVER_ERROR

        pullUntil(albumList, notification)

        waitForText(text(LibraryR.string.library_refresh_error))
        // From the first frame of the notification to its end the title keeps its place: checked on every poll
        // (each one follows a frame) until the notification closes by itself after its delay (6 s).
        val seen = mutableListOf<Float>()
        // Each poll advances the test clock by one frame and reads the tree, which is slow: 6 s of clock take longer
        // than the usual timeout.
        composeRule.waitUntil(CLOSE_TIMEOUT_MILLIS) {
            val shown = exists(notification)
            if (shown) {
                composeRule.onAllNodes(hasText("Minuit Doux")).fetchSemanticsNodes().firstOrNull()
                    ?.let { seen += it.boundsInRoot.top }
            }
            !shown
        }
        assertTrue("the notification was never sampled", seen.isNotEmpty())
        assertEquals("the title moved while the notification showed", listOf(titleTopPx), seen.distinct())
        // The pull indicator is gone with the refresh: the list is back where it was.
        assertEquals(listTop, composeRule.onNodeWithTag(DetailTags.LIST).getBoundsInRoot().top)
        assertTrue(!exists(hasTestTag(DetailTags.EMPTY_STATE)))

        waitForText("Minuit Doux")
    }

    @Test
    fun retryAsksTheServerAgainAndTheNotificationLeaves() {
        openCachedAlbum()
        fake.errorFor[getAlbumPath] = CODE_SERVER_ERROR
        pullUntil(albumList, notification)
        val before = fake.callsTo(getAlbum)
        fake.errorFor.remove(getAlbumPath)

        composeRule.onNode(hasText(text(LibraryR.string.library_retry)) and hasClickAction()).performClick()

        waitUntilTrue { fake.callsTo(getAlbum) > before }
        waitUntilGone(notification)
        assertTrue(!exists(hasTestTag(DetailTags.EMPTY_STATE)))
    }

    @Test
    fun offlineAFailedRefreshShowsNoNotification() {
        openCachedAlbum()
        connectivity.setOnline(false)
        val before = fake.callsTo(getAlbum)

        composeRule.onNodeWithTag(DetailTags.LIST).performTouchInput { swipeDown() }

        assertStaysAbsent(notification)
        assertEquals(before, fake.callsTo(getAlbum))
        waitForText("Minuit Doux")
    }

    @Test
    fun aRefusedAccountOnAPageReopensTheFormPrefilled() {
        fake.errorFor[getAlbumPath] = CODE_WRONG_CREDENTIALS
        launch()
        waitForHome()
        waitForTag(recent("al-3"))
        composeRule.onNodeWithTag(recent("al-3")).performClick()

        waitForTag(AddServerTags.FIELD_ERROR)
        assertEquals(fake.baseUrl, typed(AddServerTags.ADDRESS))
        assertEquals(FakeOpenSubsonicServer.USERNAME, typed(AddServerTags.USERNAME))
        assertEquals("", typed(AddServerTags.PASSWORD))
        assertTrue(!exists(hasTestTag(DetailTags.LIST)))
    }

    private companion object {
        const val CLOSE_TIMEOUT_MILLIS = 60_000L
        const val CODE_SERVER_ERROR = 50
        const val CODE_WRONG_CREDENTIALS = 40
    }
}
