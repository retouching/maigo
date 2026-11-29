package party.maigo.music.feature.library.playlist

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.feature.library.detail.DetailContent
import party.maigo.music.feature.library.detail.DetailPageAction
import party.maigo.music.feature.library.detail.DetailPageState
import party.maigo.music.feature.library.detail.DetailTags
import party.maigo.music.feature.library.fakes.DetailFixtures.playlist
import party.maigo.music.feature.library.fakes.DetailFixtures.track

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h2000dp")
class PlaylistScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val actions = mutableListOf<PlaylistAction>()
    private var backs = 0
    private val albums = mutableListOf<String>()
    private val artists = mutableListOf<String>()
    private lateinit var current: MutableState<PlaylistUiState>

    private fun loaded(ui: PlaylistUi = playlist().toUi()) = PlaylistUiState(DetailPageState(DetailContent.Loaded(ui)))

    private fun content(content: DetailContent<PlaylistUi>) = PlaylistUiState(DetailPageState(content))

    private fun show(state: PlaylistUiState) {
        current = mutableStateOf(state)
        composeRule.setContent {
            MaigoTheme {
                PlaylistScreen(
                    state = current.value,
                    onAction = { actions += it },
                    onBack = { backs++ },
                    onOpenAlbum = { albums += it },
                    onOpenArtist = { artists += it }
                )
            }
        }
    }

    private fun isDisabled() = SemanticsMatcher.keyIsDefined(SemanticsProperties.Disabled)

    @Test
    fun `loading shows the skeleton and the back arrow`() {
        show(content(DetailContent.Loading))

        composeRule.onNodeWithContentDescription("Loading").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(1, backs)
    }

    @Test
    fun `the loaded playlist shows its name, its owner, its meta and its tracks with their artist`() {
        show(loaded())

        composeRule.onNodeWithText("Morning commute").assertIsDisplayed()
        composeRule.onNodeWithText("alice").assertIsDisplayed()
        composeRule.onNodeWithText("32 tracks, 2 h 04 min").assertIsDisplayed()
        composeRule.onNodeWithText("Song t1").assertIsDisplayed()
        composeRule.onNodeWithText("Mira Vale").assertIsDisplayed()
        composeRule.onNodeWithText("Song t2").assertIsDisplayed()
        composeRule.onNodeWithText("Nils Arden").assertIsDisplayed()
        composeRule.onAllNodesWithText("3:42").assertCountEquals(2)
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `the French meta reads titres and 2 h 04`() {
        show(loaded())

        composeRule.onNodeWithText("32 titres, 2 h 04").assertIsDisplayed()
    }

    @Test
    fun `the playlist of another user shows its owner and the cover of the server`() {
        show(loaded(playlist(owner = "bruno", cover = CoverArt("srv", "pl-cover"), songCount = 1).toUi()))

        composeRule.onNodeWithText("bruno").assertIsDisplayed()
        composeRule.onNodeWithText("1 track, 2 h 04 min").assertIsDisplayed()
    }

    @Test
    fun `the owner is plain text, not a link`() {
        show(loaded())

        composeRule.onNodeWithText("alice").performClick()

        assertTrue(actions.isEmpty())
        assertTrue(artists.isEmpty())
    }

    @Test
    fun `the action row has no heart, a disabled download and a more button`() {
        val ui = playlist().toUi()
        show(loaded(ui))

        composeRule.onNodeWithContentDescription("Add to favorites").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Download").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Play").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Shuffle").assertIsNotEnabled()
        composeRule.onAllNodesWithContentDescription("More actions")[0].performClick()

        assertEquals(listOf(PlaylistAction.OpenMenu(ui.menu)), actions)
    }

    @Test
    fun `a tap on a track does nothing and its more button opens the track menu`() {
        val ui = playlist().toUi()
        show(loaded(ui))

        composeRule.onNodeWithText("Song t1").performClick()
        composeRule.onAllNodesWithContentDescription("More actions")[1].performClick()

        assertEquals(listOf(PlaylistAction.OpenMenu(ui.rows.first().menu)), actions)
    }

    @Test
    fun `a favorite track shows its heart and a pending one the clock`() {
        show(
            loaded(
                playlist(
                    tracks = listOf(
                        track("t1", null, favorite = true),
                        track("t2", null, favorite = true, pending = true)
                    )
                ).toUi()
            )
        )

        composeRule.onAllNodesWithContentDescription("Favorite").assertCountEquals(1)
        composeRule.onAllNodesWithContentDescription("Favorite waiting to be sent").assertCountEquals(1)
    }

    @Test
    fun `the playlist menu lists playback disabled, pins, and has no star entry`() {
        val ui = playlist().toUi()
        show(loaded(ui).copy(menu = ui.menu))

        composeRule.onNodeWithText("alice, 32 tracks").assertIsDisplayed()
        composeRule.onNodeWithText("Play next").assert(isDisabled())
        composeRule.onNodeWithText("Add to queue").assert(isDisabled())
        composeRule.onNodeWithText("Add to favorites").assertDoesNotExist()
        composeRule.onNodeWithText("Pin").performClick()

        assertEquals(listOf<PlaylistAction>(PlaylistAction.MenuTogglePin), actions)
    }

    @Test
    fun `a track menu opens the album and the artist`() {
        val ui = playlist().toUi()
        show(loaded(ui).copy(menu = ui.rows.first().menu))

        composeRule.onNodeWithText("Go to album").performClick()
        composeRule.onNodeWithText("Go to artist").performClick()

        assertEquals(listOf("al-1"), albums)
        assertEquals(listOf("ar-1"), artists)
    }

    @Test
    fun `no connection on a page never opened says the playlist is not saved, with a retry`() {
        show(content(DetailContent.NoConnectionEmpty))

        composeRule.onNodeWithText("No connection").assertIsDisplayed()
        composeRule.onNodeWithText("This playlist is not saved on the device yet.").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()

        assertEquals(listOf<PlaylistAction>(PlaylistAction.Page(DetailPageAction.Retry)), actions)
    }

    @Test
    fun `server unreachable on a page never opened says so`() {
        show(content(DetailContent.ServerUnreachableEmpty))

        composeRule.onNodeWithText("Server unreachable").assertIsDisplayed()
        composeRule.onNodeWithText("The server is not responding and this playlist is not saved on the device yet.")
            .assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `the French empty state says cette playlist`() {
        show(content(DetailContent.NoConnectionEmpty))

        composeRule.onNodeWithText("Cette playlist n'est pas encore enregistrée sur l'appareil.").assertIsDisplayed()
    }

    @Test
    fun `loading failed has a title and a retry but no sentence`() {
        show(content(DetailContent.LoadFailed))

        composeRule.onNodeWithText("Loading failed").assertIsDisplayed()
        composeRule.onNodeWithText("playlist", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Retry").performClick()

        assertEquals(listOf<PlaylistAction>(PlaylistAction.Page(DetailPageAction.Retry)), actions)
    }

    @Test
    fun `the refresh error is a notification over the content`() {
        show(loaded())
        val before = composeRule.onNodeWithText("Morning commute").getUnclippedBoundsInRoot()
        current.value = loaded().copy(page = loaded().page.copy(showRefreshError = true))

        composeRule.onNodeWithTag(DetailTags.REFRESH_ERROR).assertIsDisplayed()
        assertEquals(before, composeRule.onNodeWithText("Morning commute").getUnclippedBoundsInRoot())
        composeRule.onNodeWithContentDescription("Close").performClick()

        assertEquals(listOf<PlaylistAction>(PlaylistAction.Page(DetailPageAction.DismissError)), actions)
    }

    @Test
    fun `the list offers the refresh to screen readers`() {
        show(loaded())

        composeRule.onNodeWithTag(DetailTags.LIST)
            .assert(
                SemanticsMatcher("has the refresh action") { node ->
                    node.config.getOrNull(SemanticsActions.CustomActions).orEmpty().any { it.label == "Refresh" }
                }
            )
    }
}
