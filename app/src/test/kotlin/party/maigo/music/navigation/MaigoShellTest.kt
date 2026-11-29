package party.maigo.music.navigation

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import party.maigo.music.core.data.session.SessionEvent
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.library.Decade
import party.maigo.music.feature.favorites.navigation.FavoritesDestination
import party.maigo.music.feature.home.navigation.HomeDestination
import party.maigo.music.feature.library.navigation.LibraryDestination
import party.maigo.music.feature.search.navigation.SearchDestination
import party.maigo.music.feature.server.navigation.AddServerDestination
import party.maigo.music.feature.settings.navigation.LicensesDestination
import party.maigo.music.feature.settings.navigation.SettingsSearchDestination

/**
 * The four-tab shell on a real NavHost with stand-in screens (no Hilt): each stand-in prints what it shows, and the
 * test calls the shell's actions as the real screens' callbacks would.
 */
@RunWith(RobolectricTestRunner::class)
class MaigoShellTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val events = Channel<SessionEvent>(Channel.UNLIMITED)
    private lateinit var navController: NavHostController
    private lateinit var actions: ShellActions

    private fun show(startAtHome: Boolean = true) {
        composeRule.setContent {
            navController = rememberNavController()
            MaigoTheme {
                MaigoShell(
                    startAtHome = startAtHome,
                    sessionEvents = events.receiveAsFlow(),
                    navController = navController,
                    screens = remember { StandInScreens { actions = it } }
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun act(block: ShellActions.() -> Unit) {
        composeRule.runOnIdle { actions.block() }
        composeRule.waitForIdle()
    }

    private fun shows(text: String) {
        composeRule.onNodeWithTag(STAND_IN_SCREEN).assertTextEquals(text)
    }

    private fun tab(label: String) =
        composeRule.onNode(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

    private fun back() {
        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    private fun screens() = navController.currentBackStack.value.map { it.destination }.filterNot { it is NavGraph }

    @Test
    fun `pages and tabs change with no animation, back included`() {
        show()
        composeRule.mainClock.autoAdvance = false
        fun oneFrameShowsOnly(text: String) {
            repeat(FRAMES) { composeRule.mainClock.advanceTimeByFrame() }
            composeRule.onAllNodesWithTag(STAND_IN_SCREEN).assertCountEquals(1)
            shows(text)
        }
        composeRule.runOnIdle { actions.openAlbum("a1") }
        oneFrameShowsOnly("album:a1")
        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        oneFrameShowsOnly("home")
        tab("Search").performClick()
        oneFrameShowsOnly("search")
    }

    @Test
    fun `the system back gesture shows no preview of the page below`() {
        show()
        act { openAlbum("a1") }
        val album = composeRule.onNodeWithTag(STAND_IN_SCREEN)
        val before = album.getUnclippedBoundsInRoot()
        val dispatcher = composeRule.activity.onBackPressedDispatcher
        composeRule.runOnIdle {
            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 1200f, 0.1f, BackEventCompat.EDGE_LEFT))
            dispatcher.dispatchOnBackProgressed(BackEventCompat(400f, 1200f, 0.5f, BackEventCompat.EDGE_LEFT))
        }
        composeRule.waitForIdle()
        // The page under it is composed but stays hidden: the album keeps its place and size, nothing shrinks.
        val during = composeRule.onNode(hasText("album:a1")).getUnclippedBoundsInRoot()
        assertEquals(before, during)
        composeRule.runOnIdle { dispatcher.onBackPressed() }
        composeRule.waitForIdle()
        shows("home")
    }

    @Test
    fun `each tab keeps its own stack`() {
        show()
        tab("Search").performClick()
        shows("search")
        act { openAlbum("a1") }
        shows("album:a1")
        assertTrue(navController.currentDestination?.parent?.hasRoute<SearchGraph>() == true)

        tab("Home").performClick()
        shows("home")
        tab("Home").assertIsSelected()

        tab("Search").performClick()
        shows("album:a1")
        tab("Search").assertIsSelected()
        tab("Home").assertIsNotSelected()
    }

    @Test
    fun `an artist opened from an album of the library stays in the library`() {
        show()
        tab("Library").performClick()
        act { openAlbum("a1") }
        act { openArtist("r1") }
        shows("artist:r1")
        tab("Library").assertIsSelected()

        tab("Home").performClick()
        tab("Library").performClick()
        shows("artist:r1")
        back()
        shows("album:a1")
        back()
        shows("library:null|null")
    }

    @Test
    fun `the home and the search keep apart stacks of the same page type`() {
        show()
        act { openAlbum("home-album") }
        tab("Search").performClick()
        act { openAlbum("search-album") }
        tab("Home").performClick()
        shows("album:home-album")
        tab("Home").assertIsSelected()
        tab("Search").performClick()
        shows("album:search-album")
    }

    @Test
    fun `a tap on the current tab goes back to its root`() {
        show()
        tab("Favorites").performClick()
        act { openAlbum("a1") }
        act { openArtist("r1") }
        tab("Favorites").performClick()
        shows("favorites")
        assertEquals(listOf("home", "favorites"), screens().map { it.label() })
    }

    @Test
    fun `back on the root of another tab goes home, then back closes the app`() {
        show()
        tab("Favorites").performClick()
        shows("favorites")
        back()
        shows("home")
        tab("Home").assertIsSelected()
        assertFalse(composeRule.activity.isFinishing)
        back()
        assertTrue(composeRule.activity.isFinishing)
    }

    @Test
    fun `go to album on its own page pushes nothing`() {
        show()
        act { openAlbum("a1") }
        val before = screens().size
        act { openAlbum("a1") }
        assertEquals(before, screens().size)
        act { openAlbum("a2") }
        assertEquals(before + 1, screens().size)
        shows("album:a2")
        act { openArtist("r1") }
        act { openArtist("r1") }
        assertEquals(before + 2, screens().size)
        act { openPlaylist("p1") }
        act { openPlaylist("p1") }
        assertEquals(before + 3, screens().size)
    }

    @Test
    fun `the bar shows on pages and settings, not on the settings search nor the add-server screen`() {
        show()
        composeRule.onNodeWithTag(ShellTags.BOTTOM_BAR).assertExists()
        act { openAlbum("a1") }
        composeRule.onNodeWithTag(ShellTags.BOTTOM_BAR).assertExists()
        act { openSettings() }
        shows("settings")
        composeRule.onNodeWithTag(ShellTags.BOTTOM_BAR).assertExists()
        tab("Home").assertIsSelected()
        composeRule.runOnIdle { navController.navigate(LicensesDestination) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ShellTags.BOTTOM_BAR).assertExists()
        back()
        composeRule.runOnIdle { navController.navigate(SettingsSearchDestination) }
        composeRule.waitForIdle()
        shows("settings-search")
        composeRule.onNodeWithTag(ShellTags.BOTTOM_BAR).assertDoesNotExist()
        back()
        shows("settings")
        back()
        shows("album:a1")
    }

    @Test
    fun `the pages end where the bar starts`() {
        show()
        act { openAlbum("a1") }
        val content = composeRule.onNodeWithTag(ShellTags.CONTENT).getUnclippedBoundsInRoot()
        val bar = composeRule.onNodeWithTag(ShellTags.BOTTOM_BAR).getUnclippedBoundsInRoot()
        assertEquals(content.bottom, bar.top)
        assertEquals(composeRule.onRoot().getUnclippedBoundsInRoot().bottom, bar.bottom)
    }

    @Test
    fun `without the bar, the pages end above the keyboard`() {
        show()
        act { openSettings() }
        composeRule.runOnIdle { navController.navigate(SettingsSearchDestination) }
        composeRule.waitForIdle()
        composeRule.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, KEYBOARD_PX))
                .setVisible(WindowInsetsCompat.Type.ime(), true)
                .build()
            ViewCompat.dispatchApplyWindowInsets(composeRule.activity.window.decorView, insets)
        }
        composeRule.waitForIdle()
        val keyboard = with(composeRule.density) { KEYBOARD_PX.toDp() }
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        val content = composeRule.onNodeWithTag(ShellTags.CONTENT).getUnclippedBoundsInRoot()
        assertEquals(root.bottom - keyboard, content.bottom)
    }

    @Test
    fun `the add-server screen has no bar, and a saved server opens the home alone`() {
        show(startAtHome = false)
        shows("add-server:null|null|false")
        composeRule.onNodeWithTag(ShellTags.BOTTOM_BAR).assertDoesNotExist()
        act { serverSaved() }
        shows("home")
        composeRule.onNodeWithTag(ShellTags.BOTTOM_BAR).assertExists()
        assertEquals(listOf("home"), screens().map { it.label() })
        tab("Search").performClick()
        back()
        back()
        assertTrue(composeRule.activity.isFinishing)
    }

    @Test
    fun `the library receives the home's filter as a new root of its tab`() {
        show()
        tab("Library").performClick()
        act { openAlbum("a1") }
        tab("Home").performClick()

        act { openLibrary("Jazz", null) }
        shows("library:Jazz|null")
        tab("Library").assertIsSelected()
        assertEquals(listOf("home", "library"), screens().map { it.label() })

        tab("Home").performClick()
        act { openLibrary(null, Decade.Y2010s) }
        shows("library:null|${Decade.Y2010s.key}")
        tab("Home").performClick()
        tab("Library").performClick()
        shows("library:null|${Decade.Y2010s.key}")
        back()
        shows("home")
    }

    @Test
    fun `the library stack replaced by the home's filter never comes back`() {
        show()
        tab("Library").performClick()
        act { openAlbum("a1") }
        tab("Home").performClick()
        act { openLibrary("Jazz", null) }
        act { openAlbum("a2") }

        tab("Home").performClick()
        tab("Library").performClick()
        shows("album:a2")
        back()
        shows("library:Jazz|null")
        back()
        shows("home")
    }

    @Test
    fun `a double tap on a genre tile opens the library once`() {
        show()
        act {
            openLibrary("Jazz", null)
            openLibrary("Jazz", null)
        }
        shows("library:Jazz|null")
        assertEquals(listOf("home", "library"), screens().map { it.label() })
        back()
        shows("home")
    }

    @Test
    fun `a sign-out from another tab drops the saved home pages`() {
        show()
        act { openAlbum("a1") }
        tab("Search").performClick()

        events.trySend(SessionEvent.SignedOut)
        composeRule.waitForIdle()
        shows("add-server:null|null|false")

        act { serverSaved() }
        shows("home")
        assertEquals(listOf("home"), screens().map { it.label() })
        tab("Search").performClick()
        tab("Home").performClick()
        shows("home")
        assertEquals(listOf("home"), screens().map { it.label() })
    }

    @Test
    fun `the favorites tile opens the favorites tab`() {
        show()
        act { openFavorites() }
        shows("favorites")
        tab("Favorites").assertIsSelected()
        back()
        shows("home")
    }

    @Test
    fun `settings go back to the page under them`() {
        show()
        act { openSettings() }
        act { back() }
        shows("home")
        assertEquals(listOf("home"), screens().map { it.label() })
    }

    @Test
    fun `a sign-out clears every stack, saved tabs included`() {
        show()
        tab("Search").performClick()
        act { openAlbum("a1") }
        tab("Home").performClick()
        act { openArtist("r1") }

        events.trySend(SessionEvent.SignedOut)
        composeRule.waitForIdle()
        shows("add-server:null|null|false")
        assertEquals(listOf("add-server"), screens().map { it.label() })

        act { serverSaved() }
        shows("home")
        tab("Search").performClick()
        shows("search")
        assertEquals(listOf("home", "search"), screens().map { it.label() })
    }

    private companion object {
        const val KEYBOARD_PX = 300
    }

    private fun NavDestination.label(): String = when {
        hasRoute<HomeDestination>() -> "home"
        hasRoute<SearchDestination>() -> "search"
        hasRoute<LibraryDestination>() -> "library"
        hasRoute<FavoritesDestination>() -> "favorites"
        hasRoute<AddServerDestination>() -> "add-server"
        else -> route.orEmpty().substringAfterLast('.').substringBefore('/')
    }
}

/** About 100 ms: the host swaps pages within a few frames, the default 700 ms fade kept both on screen. */
private const val FRAMES = 6
