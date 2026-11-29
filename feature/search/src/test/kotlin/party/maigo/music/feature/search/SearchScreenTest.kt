package party.maigo.music.feature.search

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.core.model.search.SearchAlbum
import party.maigo.music.core.model.search.SearchArtist
import party.maigo.music.core.model.search.SearchArtistRef
import party.maigo.music.core.model.search.SearchFilter
import party.maigo.music.core.model.search.SearchSort
import party.maigo.music.core.model.search.SearchTrack
import party.maigo.music.feature.search.fakes.SearchFixtures.album
import party.maigo.music.feature.search.fakes.SearchFixtures.artist
import party.maigo.music.feature.search.fakes.SearchFixtures.results
import party.maigo.music.feature.search.fakes.SearchFixtures.track

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h2000dp")
class SearchScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val actions = mutableListOf<SearchAction>()
    private val texts = mutableListOf<String>()
    private val albums = mutableListOf<String>()
    private val artists = mutableListOf<String>()
    private val current = mutableStateOf(SearchUiState())

    private fun show(state: SearchUiState) {
        current.value = state
        composeRule.setContent {
            MaigoTheme {
                SearchScreen(
                    state = current.value,
                    onAction = { if (it is SearchAction.QueryChanged) texts += it.text else actions += it },
                    onOpenAlbum = { albums += it },
                    onOpenArtist = { artists += it }
                )
            }
        }
    }

    @Suppress("LongParameterList") // a fixture with a default for each field the tests vary
    private fun typed(
        query: String = "nuit",
        filter: SearchFilter = SearchFilter.All,
        sort: SearchSort = SearchSort.Relevance,
        busy: Boolean = false,
        menu: SearchMenuUi? = null,
        tracks: List<SearchTrack> = listOf(track("1", "Nuit claire")),
        artistRows: List<SearchArtist> = listOf(artist("a1", "Nuit Polaire")),
        albumRows: List<SearchAlbum> = listOf(album("b1", "Nuits de juillet"))
    ): SearchUiState {
        val ui = results(tracks, artistRows, albumRows).toUi(filter)
        return SearchUiState(
            query = query,
            filter = filter,
            sort = sort,
            results = ui,
            busy = busy,
            menu = menu
        )
    }

    @Test
    fun `figure 6-1 shows the title, the field and the recent searches`() {
        show(SearchUiState(recents = persistentListOf("nuit", "Mira Vale")))
        composeRule.onNodeWithText("Search").assertIsDisplayed()
        composeRule.onNodeWithText("Tracks, artists, albums").assertIsDisplayed()
        composeRule.onNodeWithText("Recent searches").assertIsDisplayed()
        composeRule.onNodeWithText("Clear").assertIsDisplayed()
        composeRule.onNodeWithText("nuit").assertIsDisplayed()
        composeRule.onNodeWithText("Mira Vale").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Remove “nuit”").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Remove “Mira Vale”").assertIsDisplayed()
        composeRule.onNodeWithTag(SearchTags.CHIPS).assertDoesNotExist()
    }

    @Test
    fun `a recent search runs again and its cross removes it`() {
        show(SearchUiState(recents = persistentListOf("nuit", "Mira Vale")))
        composeRule.onNodeWithText("Mira Vale").performClick()
        composeRule.onNodeWithContentDescription("Remove “nuit”").performClick()
        composeRule.onNodeWithText("Clear").performClick()
        assertEquals(
            listOf(
                SearchAction.SelectRecent("Mira Vale"),
                SearchAction.DeleteRecent("nuit"),
                SearchAction.ClearRecents
            ),
            actions
        )
    }

    @Test
    fun `figure 6-2 shows nothing under the field without a recent search`() {
        show(SearchUiState())
        composeRule.onNodeWithText("Tracks, artists, albums").assertIsDisplayed()
        composeRule.onNodeWithText("Recent searches").assertDoesNotExist()
        composeRule.onNodeWithText("Clear").assertDoesNotExist()
        composeRule.onNodeWithTag(SearchTags.EMPTY_STATE).assertDoesNotExist()
    }

    @Test
    fun `typing tells the view model and the keyboard action submits`() {
        show(SearchUiState())
        composeRule.onNode(hasSetTextAction()).performTextInput("nuit")
        composeRule.onNode(hasSetTextAction()).performImeAction()
        composeRule.waitForIdle()
        assertTrue(texts.contains("nuit"))
        assertTrue(actions.contains(SearchAction.Submit))
    }

    @Test
    fun `a field restored with text tells the view model, once`() {
        show(SearchUiState(query = "abc"))
        composeRule.waitForIdle()
        assertEquals(listOf("abc"), texts)
    }

    @Test
    fun `a track menu lists one go to artist entry per artist`() {
        val row = checkNotNull(
            typed(
                tracks = listOf(
                    track(
                        "1",
                        "Nuit claire",
                        artists = listOf(SearchArtistRef("ar1", "Mira Vale"), SearchArtistRef("ar2", "Odalys"))
                    )
                )
            ).results
        ).tracks.single()
        show(typed(menu = row.menu))
        composeRule.onNodeWithText("Odalys").performClick()
        assertEquals(listOf("ar2"), artists)
    }

    @Test
    fun `a track menu with one artist reads go to artist and an album menu goes to its artist`() {
        val tracks = listOf(track("1", artists = listOf(SearchArtistRef("ar1", "Mira Vale"))))
        show(typed(tracks = tracks, menu = checkNotNull(typed(tracks = tracks).results).tracks.single().menu))
        composeRule.onNodeWithText("Go to artist").performClick()
        assertEquals(listOf("ar1"), artists)
    }

    @Test
    fun `an album menu goes to the artist of the album`() {
        val albumRows = listOf(album("b1", "Nuits de juillet", artistId = "ar7"))
        show(
            typed(albumRows = albumRows, menu = checkNotNull(typed(albumRows = albumRows).results).albums.single().menu)
        )
        composeRule.onNodeWithText("Go to artist").performClick()
        assertEquals(listOf("ar7"), artists)
    }

    @Test
    fun `a recent search set by the view model fills the field`() {
        show(SearchUiState())
        current.value = SearchUiState(query = "velvet", querySetKey = 1)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("velvet").assertIsDisplayed()
    }

    @Test
    fun `figure 6-3 groups the results under chips with the sort at their end`() {
        show(typed(busy = true))
        composeRule.onNodeWithText("All").assertIsSelected()
        composeRule.onAllNodesWithText("Artists").onFirst().assertIsNotSelected()
        composeRule.onNodeWithTag(SearchTags.SORT).assertIsDisplayed()
        composeRule.onAllNodesWithText("Tracks").assertCountEquals(2) // the chip and the group
        composeRule.onNodeWithText("Nuit claire").assertIsDisplayed()
        composeRule.onNodeWithText("Nuit Polaire").assertIsDisplayed()
        composeRule.onNodeWithText("Artist").assertIsDisplayed()
        composeRule.onNodeWithText("Nuits de juillet").assertIsDisplayed()
        composeRule.onNodeWithText("Album, Lune Rousse").assertIsDisplayed()
        composeRule.onNodeWithText("See all").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Loading").assertIsDisplayed()
    }

    @Test
    fun `see all appears on a kind with more rows and picks its chip`() {
        val many = (1..5).map { track("t$it", "Nuit $it") }
        show(typed(tracks = many))
        composeRule.onNodeWithText("Nuit 4").assertDoesNotExist()
        composeRule.onNodeWithText("See all").performClick()
        assertEquals(listOf<SearchAction>(SearchAction.SelectFilter(SearchFilter.Tracks)), actions)
    }

    @Test
    fun `a chip click selects its filter`() {
        show(typed())
        composeRule.onAllNodesWithText("Albums").onFirst().performClick()
        assertEquals(listOf<SearchAction>(SearchAction.SelectFilter(SearchFilter.Albums)), actions)
    }

    @Test
    fun `figure 6-4 words albums as artist and year under the albums chip with the sort open`() {
        show(
            typed(
                filter = SearchFilter.Albums,
                sort = SearchSort.Year,
                tracks = emptyList(),
                artistRows = emptyList(),
                albumRows = listOf(album("b1", "Nuits de juillet", "Lune Rousse", 2023))
            )
        )
        composeRule.onNodeWithText("Albums").assertIsSelected()
        composeRule.onNodeWithText("Lune Rousse, 2023").assertIsDisplayed()
        composeRule.onNodeWithText("Nuit claire").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Sort, Year").performClick()
        composeRule.onNodeWithText("Sort by").assertIsDisplayed()
        composeRule.onNodeWithText("Relevance").assertIsDisplayed()
        composeRule.onNodeWithText("A-Z").assertIsDisplayed()
        composeRule.onNodeWithText("Relevance").performClick()
        assertEquals(listOf<SearchAction>(SearchAction.SelectSort(SearchSort.Relevance)), actions)
    }

    @Test
    fun `figure 6-5 says there is no result for the query, per chip`() {
        val cases = mapOf(
            SearchFilter.All to "No track, artist or album for “zqxw”.",
            SearchFilter.Tracks to "No track for “zqxw”.",
            SearchFilter.Artists to "No artist for “zqxw”.",
            SearchFilter.Albums to "No album for “zqxw”."
        )
        for ((filter, body) in cases) {
            current.value = SearchUiState(
                query = "zqxw",
                filter = filter,
                results = SearchResultsUi(),
                noResultsFor = "zqxw"
            )
            if (filter == SearchFilter.All) show(current.value)
            composeRule.waitForIdle()
            composeRule.onNodeWithText("No results").assertIsDisplayed()
            composeRule.onNodeWithText(body).assertIsDisplayed()
        }
    }

    @Test
    fun `figure 6-6 offline shows the same results with no mention`() {
        // The view model gives no state for connectivity: the screen cannot add a line about it.
        show(typed())
        composeRule.onNodeWithText("Nuit claire").assertIsDisplayed()
        composeRule.onNodeWithText("Offline", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("device", substring = true, ignoreCase = true).assertDoesNotExist()
    }

    @Test
    fun `an artist and an album open their page and keep the query`() {
        show(typed())
        composeRule.onNodeWithText("Nuit Polaire").performClick()
        composeRule.onNodeWithText("Nuits de juillet").performClick()
        assertEquals(listOf("a1"), artists)
        assertEquals(listOf("b1"), albums)
        assertEquals(2, actions.count { it == SearchAction.Submit })
    }

    @Test
    fun `a track opens nothing`() {
        show(typed())
        composeRule.onNodeWithText("Nuit claire").performClick()
        assertTrue(actions.isEmpty())
        assertTrue(albums.isEmpty() && artists.isEmpty())
    }

    @Test
    fun `the more button and a long press open the menu of the row`() {
        show(typed())
        composeRule.onAllNodesWithContentDescription("More actions").onFirst().performClick()
        composeRule.onNodeWithText("Nuit claire").performTouchInput { longClick() }
        val menus = actions.filterIsInstance<SearchAction.OpenMenu>()
        assertEquals(2, menus.size)
        assertTrue(menus.all { it.menu.target is MenuTarget.Track })
    }

    @Test
    fun `the open menu of a track goes to its album and keeps the query`() {
        val row = checkNotNull(typed().results).tracks.single()
        show(typed(menu = row.menu))
        composeRule.onNodeWithText("Add to favorites").assertExists()
        composeRule.onNodeWithText("Go to album").performClick()
        assertEquals(listOf("al-1"), albums)
        assertTrue(actions.contains(SearchAction.CloseMenu))
    }

    @Test
    fun `an artist menu is subtitled Artist`() {
        val row = checkNotNull(typed().results).artists.single()
        show(typed(menu = row.menu))
        composeRule.onAllNodesWithText("Artist").assertCountEquals(2) // the row and the menu header
    }
}
