package party.maigo.music.feature.favorites

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.favorites.FavoriteArtistRef
import party.maigo.music.core.model.favorites.FavoriteTrack
import party.maigo.music.core.model.favorites.FavoritesSort
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.feature.favorites.fakes.FavoritesFixtures.Waiting
import party.maigo.music.feature.favorites.fakes.FavoritesFixtures.album
import party.maigo.music.feature.favorites.fakes.FavoritesFixtures.artist
import party.maigo.music.feature.favorites.fakes.FavoritesFixtures.track

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h2000dp")
class FavoritesScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val actions = mutableListOf<FavoritesAction>()
    private val albums = mutableListOf<String>()
    private val artists = mutableListOf<String>()
    private val current = mutableStateOf(FavoritesUiState())

    private fun show(state: FavoritesUiState) {
        current.value = state
        composeRule.setContent {
            MaigoTheme {
                FavoritesScreen(
                    state = current.value,
                    onAction = { actions += it },
                    onOpenAlbum = { albums += it },
                    onOpenArtist = { artists += it }
                )
            }
        }
    }

    private fun tracksState(
        rows: List<FavoriteTrack> = listOf(
            track("t1", "Lampadaires", "Mira Vale", durationMs = 245_000L),
            track("t2", "Septième étage", "Mira Vale", durationMs = 236_000L)
        ),
        sort: FavoritesSort = FavoritesSort.Default,
        menu: FavoritesMenuUi? = null,
        refreshError: Boolean = false
    ) = FavoritesUiState(
        tab = FavoritesTab.Tracks,
        sort = sort,
        content = FavoritesContent.Tracks(
            rows.map { it.toUi() }.toImmutableList(),
            FavoritesMetaUi(rows.size, rows.sumOf { it.durationMs })
        ),
        showRefreshError = refreshError,
        menu = menu
    )

    @Test
    fun `figure 8-1 shows the title, the chips, the sort button, the action row and the track rows`() {
        show(tracksState())

        composeRule.onNodeWithText("Favorites").assertIsDisplayed()
        composeRule.onNodeWithText("Tracks").assertIsSelected()
        composeRule.onNodeWithText("Albums").assertIsNotSelected()
        composeRule.onNodeWithText("Artists").assertIsNotSelected()
        composeRule.onNodeWithTag(FavoritesTags.SORT).assertIsDisplayed()
        composeRule.onNodeWithText("2 tracks, 8 min").assertIsDisplayed()
        composeRule.onNodeWithText("Lampadaires").assertIsDisplayed()
        composeRule.onNodeWithText("Septième étage").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("Favorite").assertCountEquals(2)
    }

    @Test
    fun `the action row has download, shuffle and play disabled, and no heart and no more button of its own`() {
        show(tracksState())

        composeRule.onNodeWithContentDescription("Download").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Shuffle").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Play").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Add to favorites").assertDoesNotExist()
        // The only « … » buttons are the ones of the two track rows.
        composeRule.onAllNodesWithContentDescription("More actions").assertCountEquals(2)
    }

    @Test
    fun `the sort button names the order and offers the two orders`() {
        show(tracksState())

        composeRule.onNodeWithContentDescription("Sort, Recently added").performClick()
        composeRule.onNodeWithText("A-Z").performClick()

        assertEquals(listOf(FavoritesAction.SelectSort(FavoritesSort.AToZ)), actions)
    }

    @Test
    fun `a chip asks for its list`() {
        show(tracksState())

        composeRule.onNodeWithText("Albums").performClick()
        composeRule.onNodeWithText("Artists").performClick()

        assertEquals(
            listOf(FavoritesAction.SelectTab(FavoritesTab.Albums), FavoritesAction.SelectTab(FavoritesTab.Artists)),
            actions
        )
    }

    @Test
    fun `figure 8-5 shows a star waiting to be sent with the gray heart and its clock`() {
        show(tracksState(rows = listOf(track("t1", "Orbitale", state = Waiting), track("t2", "Velours"))))

        composeRule.onNodeWithContentDescription("Favorite waiting to be sent").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Favorite").assertIsDisplayed()
    }

    @Test
    fun `figure 8-2 shows the album grid with its action row, a tap opens the album`() {
        val rows = listOf(album("al1", "Les Heures Bleues"), album("al2", "Halo de sodium"), album("al3", "Velours"))
        show(
            FavoritesUiState(
                tab = FavoritesTab.Albums,
                content = FavoritesContent.Albums(
                    rows.map { it.toUi() }.toImmutableList(),
                    FavoritesMetaUi(count = 3, durationMs = 3 * 3_840_000L)
                )
            )
        )

        composeRule.onNodeWithText("3 albums, 3 h 12 min").assertIsDisplayed()
        composeRule.onNodeWithText("Les Heures Bleues").performClick()
        composeRule.onNodeWithText("Velours").performClick()
        assertEquals(listOf("al1", "al3"), albums)
        composeRule.onNodeWithText("Les Heures Bleues").performTouchInput { longClick() }
        assertTrue(actions.single() is FavoritesAction.OpenMenu)
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `in French the albums row reads hours without a unit for the minutes`() {
        val rows = listOf(album("al1", "Les Heures Bleues"))
        show(
            FavoritesUiState(
                tab = FavoritesTab.Albums,
                content = FavoritesContent.Albums(
                    rows.map { it.toUi() }.toImmutableList(),
                    FavoritesMetaUi(count = 4, durationMs = 4 * 2_880_000L)
                )
            )
        )

        composeRule.onNodeWithText("4 albums, 3 h 12").assertIsDisplayed()
        composeRule.onNodeWithText("Favoris").assertIsDisplayed()
    }

    @Test
    fun `figure 8-3 shows the artist list with its action row, a tap opens the artist`() {
        val rows = listOf(artist("ar1", "Mira Vale", albumCount = 3), artist("ar2", "Odalys", albumCount = 1))
        show(
            FavoritesUiState(
                tab = FavoritesTab.Artists,
                content = FavoritesContent.Artists(
                    rows.map { it.toUi() }.toImmutableList(),
                    FavoritesMetaUi(count = 2, durationMs = 0L)
                )
            )
        )

        composeRule.onNodeWithText("2 artists").assertIsDisplayed()
        composeRule.onNodeWithText("3 albums").assertIsDisplayed()
        composeRule.onNodeWithText("1 album").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Play").assertIsNotEnabled()
        composeRule.onNodeWithText("Odalys").performClick()
        assertEquals(listOf("ar2"), artists)
    }

    @Test
    fun `figure 8-4 states that nothing is a favorite, with a sentence per chip and no action row`() {
        listOf(
            FavoritesTab.Tracks to "No favorite tracks yet.",
            FavoritesTab.Albums to "No favorite albums yet.",
            FavoritesTab.Artists to "No favorite artists yet."
        ).forEach { (tab, sentence) ->
            val state = FavoritesUiState(tab = tab, content = FavoritesContent.Empty)
            if (tab == FavoritesTab.Tracks) show(state) else current.value = state
            composeRule.onNodeWithText("No favorites").assertIsDisplayed()
            composeRule.onNodeWithText(sentence).assertIsDisplayed()
            composeRule.onNodeWithTag(FavoritesTags.ACTIONS).assertDoesNotExist()
        }
    }

    @Test
    fun `no connection and server unreachable offer a retry, loading failed too`() {
        show(FavoritesUiState(content = FavoritesContent.NoConnectionEmpty))
        composeRule.onNodeWithText("No connection").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()
        current.value = FavoritesUiState(content = FavoritesContent.ServerUnreachableEmpty)
        composeRule.onNodeWithText("Server unreachable").assertIsDisplayed()
        current.value = FavoritesUiState(content = FavoritesContent.LoadFailed)
        composeRule.onNodeWithText("Loading failed").assertIsDisplayed()

        assertEquals(listOf(FavoritesAction.Retry), actions)
    }

    @Test
    fun `loading shows a thin bar and no action row`() {
        show(FavoritesUiState(content = FavoritesContent.Loading))

        composeRule.onNodeWithTag(FavoritesTags.LOADING).assertIsDisplayed()
        composeRule.onNodeWithTag(FavoritesTags.ACTIONS).assertDoesNotExist()
    }

    @Test
    fun `the refresh error is a notification with a retry and a cross`() {
        show(tracksState(refreshError = true))

        composeRule.onNodeWithTag(FavoritesTags.REFRESH_ERROR).assertIsDisplayed()
        composeRule.onNodeWithText("Refresh failed").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()

        assertEquals(listOf(FavoritesAction.Retry), actions)
    }

    @Test
    fun `the more button and a long press open the menu of the row`() {
        show(tracksState())

        composeRule.onAllNodesWithContentDescription("More actions").onFirst().performClick()
        composeRule.onNodeWithText("Lampadaires").performTouchInput { longClick() }

        val menus = actions.filterIsInstance<FavoritesAction.OpenMenu>()
        assertEquals(2, menus.size)
        assertTrue(menus.all { it.menu.target is MenuTarget.Track })
    }

    @Test
    fun `a track menu lists one go to artist entry per artist and the album`() {
        val row = track(
            "t1",
            "Lampadaires",
            albumId = "al7",
            artists = listOf(FavoriteArtistRef("ar1", "Mira Vale"), FavoriteArtistRef("ar2", "Odalys"))
        ).toUi()
        show(tracksState(rows = listOf(track("t1", "Lampadaires")), menu = row.menu))

        composeRule.onNodeWithText("Go to album").performClick()
        composeRule.onNodeWithText("Odalys").performClick()

        assertEquals(listOf("al7"), albums)
        assertEquals(listOf("ar2"), artists)
    }

    @Test
    fun `an album menu goes to its artist when one is known`() {
        val row = album("al1", "Les Heures Bleues", artistId = "ar4").toUi()
        show(
            FavoritesUiState(
                tab = FavoritesTab.Albums,
                content = FavoritesContent.Albums(listOf(row).toImmutableList(), FavoritesMetaUi(1, 0L)),
                menu = row.menu
            )
        )

        composeRule.onNodeWithText("Go to artist").performClick()

        assertEquals(listOf("ar4"), artists)
    }
}
