package party.maigo.music.feature.home

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpRect
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import party.maigo.music.core.designsystem.theme.MaigoSizes
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.home.CoverArt

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h2000dp")
class HomeScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val actions = mutableListOf<HomeAction>()

    private fun album(id: String, kind: String) = HomeAlbumUi(
        key = "$kind-$id",
        title = "Album $id",
        subtitle = "Artist $id",
        cover = CoverArt("srv", "cv-$id"),
        placeholder = coverPlaceholderFor("cv-$id")
    )

    private fun loaded(frequent: Boolean = true) = HomeUiContent.Loaded(
        tileRows = persistentListOf(
            persistentListOf(
                HomeTileUi.Favorites,
                HomeTileUi.Media("tile-playlist-p1", "Mix one", null, coverPlaceholderFor("p1"))
            ),
            persistentListOf(
                HomeTileUi.Media("tile-album-a1", "Album tile", CoverArt("srv", "ca1"), coverPlaceholderFor("ca1"))
            )
        ),
        recent = listOf(album("r1", "recent"), album("r2", "recent")).toImmutableList(),
        frequent = if (frequent) listOf(album("f1", "frequent")).toImmutableList() else persistentListOf(),
        newest = listOf(album("n1", "newest")).toImmutableList()
    )

    private fun show(state: HomeUiState) {
        composeRule.setContent {
            MaigoTheme { HomeScreen(state = state, onAction = { actions += it }) }
        }
    }

    private fun state(
        content: HomeUiContent,
        greeting: HomeGreeting = HomeGreeting.Evening,
        isRefreshing: Boolean = false,
        showRefreshError: Boolean = false
    ) = HomeUiState(greeting, "alice", content, isRefreshing, showRefreshError)

    @Test
    fun `loaded home shows the greeting, chips, tiles, rows and the single tab`() {
        show(state(loaded()))

        composeRule.onNodeWithText("Good evening alice").assertIsDisplayed()
        composeRule.onNodeWithText("All").assertIsSelected()
        listOf("Albums", "Playlists", "Artists").forEach { composeRule.onNodeWithText(it).assertIsDisplayed() }
        listOf("Favorites", "Mix one", "Album tile").forEach { composeRule.onNodeWithText(it).assertIsDisplayed() }
        listOf("Recent", "Most played", "New albums").forEach { composeRule.onNodeWithText(it).assertIsDisplayed() }
        composeRule.onNodeWithText("Album r1").assertIsDisplayed()
        composeRule.onNodeWithText("Artist n1").assertIsDisplayed()
        composeRule.onNodeWithText("Home").assertIsDisplayed()
    }

    /**
     * The 30dp pill of the first chip, rebuilt from the chip's center: Robolectric's fallback font makes the chip
     * taller than 30dp, which a real font never does.
     */
    private fun firstChipBounds(): DpRect {
        val node = composeRule
            .onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))[0]
            .getUnclippedBoundsInRoot()
        val half = MaigoSizes().chipHeight / 2
        val center = (node.top + node.bottom) / 2
        return DpRect(node.left, center - half, node.right, center + half)
    }

    @Test
    fun `the greeting title is 16dp above the chips`() {
        show(state(loaded()))

        val title = composeRule.onNodeWithText("Good evening alice").getUnclippedBoundsInRoot()
        val chip = firstChipBounds()
        assertEquals(16f, (chip.top - title.bottom).value, 0.5f)
    }

    @Test
    fun `the chips are 16dp above the tiles`() {
        show(state(loaded()))

        val chip = firstChipBounds()
        val tile = composeRule.onNodeWithTag("tile-playlist-p1").getUnclippedBoundsInRoot()
        assertEquals(16f, (tile.top - chip.bottom).value, 0.5f)
    }

    @Test
    fun `the chips are 16dp above the loading skeletons`() {
        show(state(HomeUiContent.Loading))

        val chip = firstChipBounds()
        val skeleton = composeRule.onAllNodesWithTag(HomeTags.SKELETON_TILE)[0].getUnclippedBoundsInRoot()
        assertEquals(16f, (skeleton.top - chip.bottom).value, 0.5f)
    }

    @Test
    fun `no greeting is shown until the name is known`() {
        show(state(loaded()).copy(username = ""))

        composeRule.onNodeWithText("Good evening", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Recent").assertIsDisplayed()
    }

    private fun assertGreeting(greeting: HomeGreeting, expected: String) {
        show(state(loaded(), greeting = greeting))

        composeRule.onNodeWithText("$expected alice").assertIsDisplayed()
    }

    @Test
    fun `english morning greeting reads good morning`() {
        assertGreeting(HomeGreeting.Morning, "Good morning")
    }

    @Test
    fun `english afternoon greeting reads good afternoon`() {
        assertGreeting(HomeGreeting.Afternoon, "Good afternoon")
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `french afternoon greeting reads bonjour`() {
        assertGreeting(HomeGreeting.Afternoon, "Bonjour")
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `french morning greeting reads bonjour`() {
        assertGreeting(HomeGreeting.Morning, "Bonjour")
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `french evening greeting reads bonsoir`() {
        assertGreeting(HomeGreeting.Evening, "Bonsoir")
    }

    @Test
    fun `most played row is hidden when empty`() {
        show(state(loaded(frequent = false)))

        composeRule.onNodeWithText("Most played").assertDoesNotExist()
        composeRule.onNodeWithText("Recent").assertIsDisplayed()
        composeRule.onNodeWithText("New albums").assertIsDisplayed()
    }

    @Test
    fun `loading shows skeleton blocks and the section titles, no data`() {
        show(state(HomeUiContent.Loading))

        composeRule.onAllNodesWithTag(HomeTags.SKELETON_TILE).assertCountEquals(8)
        composeRule.onAllNodesWithTag(HomeTags.SKELETON_CARD).assertCountEquals(6)
        composeRule.onNodeWithText("Recent").assertIsDisplayed()
        composeRule.onNodeWithText("Most played").assertIsDisplayed()
        composeRule.onNodeWithText("All").assertIsDisplayed()
        composeRule.onNodeWithText("Home").assertIsDisplayed()
    }

    @Test
    fun `refreshing keeps the content in place`() {
        show(state(loaded(), isRefreshing = true))

        composeRule.onNodeWithText("Favorites").assertIsDisplayed()
        composeRule.onNodeWithText("Album r1").assertIsDisplayed()
        composeRule.onNodeWithText("Refresh failed").assertDoesNotExist()
    }

    @Test
    fun `server unreachable empty shows its text with a retry that sends the action`() {
        show(state(HomeUiContent.ServerUnreachableEmpty))

        composeRule.onNodeWithText("Server unreachable").assertIsDisplayed()
        composeRule.onNodeWithText("The server is not responding and nothing is saved on the device yet.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()

        assertEquals(listOf<HomeAction>(HomeAction.Retry), actions)
    }

    @Test
    fun `offline empty shows its text with a retry that sends the action`() {
        show(state(HomeUiContent.NoConnectionEmpty))

        composeRule.onNodeWithText("No connection").assertIsDisplayed()
        composeRule.onNodeWithText("Nothing is saved on the device yet.").assertIsDisplayed()
        composeRule.onNodeWithText("All").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()

        assertEquals(listOf<HomeAction>(HomeAction.Retry), actions)
    }

    @Test
    fun `refresh error line sits under the title with retry and a cross that closes it`() {
        show(state(loaded(), showRefreshError = true))

        composeRule.onNodeWithText("Refresh failed").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()
        composeRule.onNodeWithContentDescription("Close").performClick()

        assertEquals(listOf(HomeAction.Retry, HomeAction.DismissError), actions)
    }

    @Test
    fun `refresh error line is absent when the flag is off`() {
        show(state(loaded()))

        composeRule.onNodeWithText("Refresh failed").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Close").assertDoesNotExist()
    }

    @Test
    fun `empty library shows its title and sentence`() {
        show(state(HomeUiContent.EmptyLibrary))

        composeRule.onNodeWithText("Empty library").assertIsDisplayed()
        composeRule.onNodeWithText("No music on the server yet.").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").assertDoesNotExist()
    }

    @Test
    fun `load failed shows the failure title with a retry`() {
        show(state(HomeUiContent.LoadFailed))

        composeRule.onNodeWithText("Loading failed").assertIsDisplayed()
        composeRule.onNodeWithText("Refresh failed").assertDoesNotExist()
        composeRule.onNodeWithText("No connection").assertDoesNotExist()
        composeRule.onNodeWithText("Retry").performClick()

        assertEquals(listOf<HomeAction>(HomeAction.Retry), actions)
    }

    @Test
    fun `loading is announced politely as loading`() {
        show(state(HomeUiContent.Loading))

        val list = composeRule.onNode(hasContentDescription("Loading"))
        list.assertExists()
        assertEquals(
            androidx.compose.ui.semantics.LiveRegionMode.Polite,
            list.fetchSemanticsNode().config.getOrNull(SemanticsProperties.LiveRegion)
        )
    }

    @Test
    fun `the list offers a refresh accessibility action`() {
        show(state(loaded()))

        val node = composeRule.onNode(
            androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)
        )
        val action = node.fetchSemanticsNode().config[SemanticsActions.CustomActions].single()
        assertEquals("Refresh", action.label)
        composeRule.runOnUiThread { action.action() }

        assertEquals(listOf<HomeAction>(HomeAction.Refresh), actions)
    }

    @Test
    fun `chips and the tab have no click action`() {
        show(state(loaded()))

        listOf("All", "Albums", "Playlists", "Artists", "Home").forEach {
            composeRule.onNode(hasText(it)).assertHasNoClickAction()
        }
        composeRule.onNodeWithText("All").assertIsSelected()
    }

    @Test
    fun `tiles and cards have no click action`() {
        show(state(loaded()))

        listOf(
            "tile-favorites",
            "tile-playlist-p1",
            "tile-album-a1",
            "recent-r1",
            "frequent-f1",
            "newest-n1"
        ).forEach { composeRule.onNodeWithTag(it).assertHasNoClickAction() }
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `texts exist in French`() {
        show(state(loaded()))

        composeRule.onNodeWithText("Bonsoir alice").assertIsDisplayed()
        composeRule.onNodeWithText("Favoris").assertIsDisplayed()
        composeRule.onNodeWithText("Les plus écoutés").assertIsDisplayed()
        composeRule.onNodeWithText("Nouveaux albums").assertIsDisplayed()
        composeRule.onNodeWithText("Accueil").assertIsDisplayed()
    }
}
