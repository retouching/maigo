package party.maigo.music

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import party.maigo.music.feature.search.R as SearchR
import party.maigo.music.feature.search.SearchTags

/**
 * Journeys of the search tab against the fake server: what is typed is answered by the cache, then by the server;
 * the chips and the sort rearrange the answer without a call; a search with no result, the recent searches, and the
 * offline cache. The calls of the fake server are counted from a clean slate once the home is loaded (the home
 * itself calls `search3` for its artists).
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class SearchJourneyTest : AppJourneyTest() {
    private fun openSearch() {
        launch()
        waitForTag(FakeOpenSubsonicServer.TRACK_TILE_TAG)
        // The home artists are in the cache once their row has been composed.
        scrollTo(homeList, hasTestTag(artistCard("ar-1")))
        composeRule.waitForIdle()
        fake.resetCalls()
        openTab(R.string.tab_search)
        waitForSelectedTab(R.string.tab_search)
    }

    private fun type(query: String) {
        textField().performTextInput(query)
    }

    private fun searchesFor(query: String) =
        fake.calls("search3").count { call -> call.params["query"].orEmpty().any { it.contains(query) } }

    private fun chip(label: Int) = hasText(text(label)) and inTag(SearchTags.CHIPS)

    private fun top(title: String) = composeRule.onNodeWithText(title).getBoundsInRoot().top

    @Test
    fun theCacheAnswersAtOnceAndTheServerAnswerComesAfterWithoutTakingItsPlace() {
        openSearch()

        // The cache ignores accents, the fake server does not: « maree » finds « Marée Haute » only in the cache.
        type("maree")
        waitForText("Marée Haute")
        waitUntilTrue { searchesFor("maree") >= 1 }
        composeRule.waitForIdle()
        waitForText("Marée Haute")
        assertTrue(!exists(hasTestTag(SearchTags.EMPTY_STATE)))

        // « Vale » is in both: the server adds nothing twice.
        textField().performTextClearance()
        type("Vale")
        waitForText("Aster Vale")
        waitUntilTrue { searchesFor("Vale") >= 1 }
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasText("Aster Vale")).assertCountEquals(1)
    }

    @Test
    fun aTrackTheCacheLacksComesFromTheServer() {
        openSearch()
        // The home saves the albums but only its quick picks as tracks: this track can only come from the server
        // (the offline journey below finds nothing for it).
        type("Piste 077")

        waitForText("Piste 077-1")
        assertTrue(searchesFor("Piste 077") >= 1)
        assertTrue(!exists(hasTestTag(SearchTags.EMPTY_STATE)))
    }

    @Test
    fun aChipKeepsOneKindAndTheSortReordersTheAlbumsWithoutAnotherCall() {
        openSearch()
        type("Album 00")
        waitFor(hasTestTag(SearchTags.CHIPS))
        composeRule.onNode(chip(SearchR.string.search_albums)).performClick()
        waitUntilTrue { searchesFor("Album 00") >= 1 }
        waitForText("Album 009")
        waitForText("Album 001")
        // Relevance keeps the cache first; A-Z puts 001 above 009, the year (newest first) the other way round.
        composeRule.onNodeWithTag(SearchTags.SORT).performClick()
        composeRule.onNode(hasText(text(SearchR.string.search_sort_a_z)) and hasClickAction()).performClick()
        waitUntilTrue { top("Album 001") < top("Album 009") }

        val calls = fake.callsTo("search3")
        composeRule.onNodeWithTag(SearchTags.SORT).performClick()
        composeRule.onNode(hasText(text(SearchR.string.search_sort_year)) and hasClickAction()).performClick()
        waitUntilTrue { top("Album 009") < top("Album 001") }
        assertEquals(calls, fake.callsTo("search3"))

        composeRule.onNode(chip(SearchR.string.search_tracks)).performClick()
        waitFor(hasTestTag(SearchTags.EMPTY_STATE))
        assertTrue(!exists(hasText("Album 009")))
    }

    @Test
    fun aSearchWithNoResultShowsTheEmptyStateWithTheQuery() {
        openSearch()

        type("zzzz")

        waitFor(hasTestTag(SearchTags.EMPTY_STATE))
        waitForText(text(SearchR.string.search_no_results))
        waitForText(text(SearchR.string.search_no_results_all, "zzzz"))
    }

    @Test
    fun aValidatedSearchIsKeptAsARecentOneAndCanBeCleared() {
        openSearch()
        assertTrue(!exists(hasTestTag(SearchTags.RECENTS)))

        type("Vale")
        waitForText("Aster Vale")
        textField().performImeAction()
        textField().performTextClearance()

        waitFor(hasTestTag(SearchTags.RECENTS))
        waitForText("Vale")

        composeRule.onNode(hasText(text(SearchR.string.search_clear)) and hasClickAction()).performClick()
        waitUntilGone(hasTestTag(SearchTags.RECENTS))
        assertTrue(!exists(hasText("Vale")))
    }

    @Test
    fun offlineTheCacheAnswersWithoutAMentionNorACall() {
        openSearch()
        connectivity.setOnline(false)
        composeRule.waitForIdle()
        fake.resetCalls()

        type("Vale")
        waitForText("Aster Vale")
        waitForText("Mira Vale")
        assertEquals(0, fake.callsTo("search3"))
        assertTrue(!exists(hasTestTag(SearchTags.EMPTY_STATE)))
        // The banner says it; the results carry no mention of their own.
        assertTrue(
            !exists(hasText(text(R.string.connectivity_offline)) and hasAnyAncestor(hasTestTag(SearchTags.LIST)))
        )

        textField().performTextClearance()
        type("Piste 077")
        waitFor(hasTestTag(SearchTags.EMPTY_STATE))
        waitForText(text(SearchR.string.search_no_results_all, "Piste 077"))
        composeRule.waitForIdle()
        assertEquals(0, fake.callsTo("search3"))
    }
}
