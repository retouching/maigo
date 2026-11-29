package party.maigo.music

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import party.maigo.music.core.designsystem.R as DesignR
import party.maigo.music.feature.home.HomeTags
import party.maigo.music.feature.home.R as HomeR
import party.maigo.music.feature.library.R as LibraryR
import party.maigo.music.feature.library.tab.LibraryTags

/**
 * Journeys of the library tab against the fake server: grid and list, the next page loaded by scrolling, the genre and
 * decade filters of the sheet, a pinned album, the offline footer and an empty library.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class LibraryJourneyTest : AppJourneyTest() {
    private fun openLibrary() {
        launch()
        waitForTag(FakeOpenSubsonicServer.TRACK_TILE_TAG)
        openTab(R.string.tab_library)
        waitForSelectedTab(R.string.tab_library)
        waitForTag(LibraryTags.LIST)
    }

    private fun entry(label: String) = hasText(label) and hasClickAction()

    private fun openFilters() {
        composeRule.onNode(hasText(text(LibraryR.string.library_filters)) and hasClickAction()).performClick()
        waitForTag(LibraryTags.FILTER_SHEET)
    }

    /** A sheet option; the sheet is a window of its own, scrolled when the option is below the fold. */
    private fun choose(option: String) {
        composeRule.onNode(entry(option)).performClick()
    }

    private fun closeFilters() {
        closeSheet()
        waitUntilGone(hasTestTag(LibraryTags.FILTER_SHEET))
    }

    /** « Second Wind » ends the A-Z list of 125 albums: it only exists once the third page (offset 100) is in. */
    private fun scrollToTheLastAlbum() {
        composeRule.waitUntil(TIMEOUT_MILLIS) {
            composeRule.onNodeWithTag(LibraryTags.LIST).performTouchInput { swipeUp(durationMillis = FLING_MILLIS) }
            composeRule.waitForIdle()
            exists(hasText("Second Wind"))
        }
    }

    private fun albumPageOffsets() = fake.calls("getAlbumList2").mapNotNull {
        it.params["offset"]?.firstOrNull()?.toInt()
    }

    @Test
    fun theAlbumsShowAsAGridThenAsAListAndBack() {
        openLibrary()
        waitForText("Album 001")
        assertTrue(!exists(hasTestTag(LIST_ROW)))

        composeRule.onNode(hasContentDescription(text(LibraryR.string.library_show_as_list))).performClick()
        waitFor(hasTestTag(LIST_ROW))
        waitFor(hasContentDescription(text(LibraryR.string.library_show_as_grid)))

        composeRule.onNode(hasContentDescription(text(LibraryR.string.library_show_as_grid))).performClick()
        waitUntilGone(hasTestTag(LIST_ROW))
        waitFor(hasContentDescription(text(LibraryR.string.library_show_as_list)))
    }

    @Test
    fun scrollingLoadsTheNextPageOfAlbums() {
        openLibrary()
        waitForText("Album 001")

        scrollToTheLastAlbum()
        assertTrue(albumPageOffsets().any { it >= 100 })
    }

    @Test
    fun aGenreFilterKeepsTheAlbumsOfThatGenre() {
        openLibrary()
        waitForText("Album 001")
        waitForText("Album 003")

        openFilters()
        choose("Chamber Pop")
        closeFilters()

        // 001 (index 1 of 3) is Chamber Pop, 003 is Dream Folk.
        waitUntilGone(hasText("Album 003"))
        waitForText("Album 001")
    }

    @Test
    fun aDecadeFilterKeepsTheAlbumsOfThatDecade() {
        openLibrary()
        waitForText("Album 001")

        openFilters()
        choose(text(LibraryR.string.library_decade_2010s))
        closeFilters()

        // 2010 to 2019: 010 (2010) takes the top of the list, 001 (2001) is out.
        waitUntilGone(hasText("Album 001"))
        waitForText("Album 010")
    }

    @Test
    fun anAlbumPinnedFromItsMenuJoinsThePinnedRow() {
        openLibrary()
        waitForText("Album 001")
        assertTrue(!exists(hasTestTag(LibraryTags.PINS)))

        composeRule.onNodeWithText("Album 001").longPress()
        waitFor(entry(text(DesignR.string.maigo_pin)))
        composeRule.onNode(entry(text(DesignR.string.maigo_pin))).performClick()
        waitFor(entry(text(DesignR.string.maigo_unpin)))
        closeSheet()
        waitUntilGone(entry(text(DesignR.string.maigo_unpin)))

        waitFor(hasTestTag(LibraryTags.PINS))
        waitForTag(pin("al-g-001"))
        waitForText(text(LibraryR.string.library_pinned))
    }

    @Test
    fun offlineTheCachedAlbumsEndWithTheCountSavedOnTheDevice() {
        launch()
        waitForTag(FakeOpenSubsonicServer.TRACK_TILE_TAG)
        composeRule.waitForIdle()

        // The home saved the albums it fetched, read back from the `albums` table. Offline from the start,
        // the library reads that cache, so the count does not depend on how far a page load got.
        connectivity.setOnline(false)
        openTab(R.string.tab_library)
        waitForSelectedTab(R.string.tab_library)
        waitForTag(LibraryTags.LIST)
        waitForText("Album 001")
        composeRule.waitUntil(TIMEOUT_MILLIS) {
            composeRule.onNodeWithTag(LibraryTags.LIST).performTouchInput { swipeUp(durationMillis = FLING_MILLIS) }
            composeRule.waitForIdle()
            exists(hasTestTag(LibraryTags.FOOTER))
        }

        val shown = composeRule.onNodeWithTag(LibraryTags.FOOTER).fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()
        val expected = holder.database.openHelper.readableDatabase
            .query("SELECT COUNT(*) FROM albums").use { cursor ->
                cursor.moveToFirst()
                cursor.getInt(0)
            }
        assertTrue("the cache holds $expected albums", expected > 0)
        assertEquals(plural(LibraryR.plurals.library_saved_albums, expected), shown)
    }

    @Test
    fun aServerWithNoMusicShowsTheEmptyLibrary() {
        fake.emptyLibrary = true
        launch()
        waitFor(hasText(text(HomeR.string.home_empty_title)) and inTag(HomeTags.EMPTY_STATE))

        openTab(R.string.tab_library)
        waitFor(hasTestTag(LibraryTags.EMPTY_STATE))
        waitForText(text(LibraryR.string.library_empty_title))
        waitForText(text(LibraryR.string.library_empty_body))
    }

    private companion object {
        const val FLING_MILLIS = 60L
    }
}
