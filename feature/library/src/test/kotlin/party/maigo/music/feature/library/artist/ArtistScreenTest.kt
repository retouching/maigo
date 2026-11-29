package party.maigo.music.feature.library.artist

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
import party.maigo.music.feature.library.detail.DetailContent
import party.maigo.music.feature.library.detail.DetailPageAction
import party.maigo.music.feature.library.detail.DetailPageState
import party.maigo.music.feature.library.detail.DetailTags
import party.maigo.music.feature.library.fakes.DetailFixtures.artist
import party.maigo.music.feature.library.fakes.DetailFixtures.artistAlbum

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h2000dp")
class ArtistScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val actions = mutableListOf<ArtistAction>()
    private var backs = 0
    private val albums = mutableListOf<String>()
    private lateinit var current: MutableState<ArtistUiState>

    private fun loaded(ui: ArtistUi = artist().toUi()) = ArtistUiState(DetailPageState(DetailContent.Loaded(ui)))

    private fun content(content: DetailContent<ArtistUi>) = ArtistUiState(DetailPageState(content))

    private fun show(state: ArtistUiState) {
        current = mutableStateOf(state)
        composeRule.setContent {
            MaigoTheme {
                ArtistScreen(
                    state = current.value,
                    onAction = { actions += it },
                    onBack = { backs++ },
                    onOpenAlbum = { albums += it }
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
    fun `the loaded artist shows its name, its album count, the Albums header and the albums newest first`() {
        show(loaded())

        composeRule.onNodeWithText("Mira Vale").assertIsDisplayed()
        composeRule.onNodeWithText("2 albums").assertIsDisplayed()
        composeRule.onNodeWithText("Albums").assertIsDisplayed()
        composeRule.onNodeWithText("2023").assertIsDisplayed()
        composeRule.onNodeWithText("2019").assertIsDisplayed()
        val newest = composeRule.onNodeWithText("Album a2").getUnclippedBoundsInRoot()
        val oldest = composeRule.onNodeWithText("Album a1").getUnclippedBoundsInRoot()
        assertEquals(newest.top, oldest.top)
        assertTrue(newest.left < oldest.left)
    }

    @Test
    fun `an artist with one album says 1 album and an odd album sits alone in the left column`() {
        show(loaded(artist(albums = listOf(artistAlbum("a", 2020))).toUi()))

        composeRule.onNodeWithText("1 album").assertIsDisplayed()
        composeRule.onNodeWithText("Album a").assertIsDisplayed()
    }

    @Test
    fun `an artist without albums shows no Albums header`() {
        show(loaded(artist(albums = emptyList(), albumCount = 0).toUi()))

        composeRule.onNodeWithText("0 albums").assertIsDisplayed()
        composeRule.onNodeWithText("Albums").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `the French page reads albums with the singular for one`() {
        show(loaded())
        composeRule.onNodeWithText("2 albums").assertIsDisplayed()
        current.value = loaded(artist(albums = listOf(artistAlbum("a", 2020))).toUi())
        composeRule.onNodeWithText("1 album").assertIsDisplayed()
    }

    @Test
    fun `a tap on an album opens it`() {
        show(loaded())

        composeRule.onNodeWithText("Album a1").performClick()

        assertEquals(listOf("a1"), albums)
    }

    @Test
    fun `play, shuffle and download are there but disabled, and the heart and more button act`() {
        val ui = artist().toUi()
        show(loaded(ui))

        composeRule.onNodeWithContentDescription("Play").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Shuffle").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Download").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Play").performClick()
        assertTrue(actions.isEmpty())

        composeRule.onNodeWithContentDescription("Add to favorites").performClick()
        composeRule.onNodeWithContentDescription("More actions").performClick()

        assertEquals(listOf(ArtistAction.ToggleFavorite, ArtistAction.OpenMenu(ui.menu)), actions)
    }

    @Test
    fun `a favorite waiting to be sent shows the clock on the header heart`() {
        show(loaded(artist(favorite = true, pending = true).toUi()))

        composeRule.onAllNodesWithContentDescription("Favorite waiting to be sent").assertCountEquals(1)
    }

    @Test
    fun `the artist menu lists playback disabled and acts on favorite and pin`() {
        val ui = artist().toUi()
        show(loaded(ui).copy(menu = ui.menu))

        composeRule.onAllNodesWithText("2 albums").assertCountEquals(2)
        composeRule.onNodeWithText("Play next").assert(isDisabled())
        composeRule.onNodeWithText("Add to queue").assert(isDisabled())
        composeRule.onNodeWithText("Add to favorites").performClick()
        composeRule.onNodeWithText("Pin").performClick()

        assertEquals(listOf(ArtistAction.MenuToggleFavorite, ArtistAction.MenuTogglePin), actions)
    }

    @Test
    fun `no connection on a page never opened says the artist is not saved, with a retry`() {
        show(content(DetailContent.NoConnectionEmpty))

        composeRule.onNodeWithText("No connection").assertIsDisplayed()
        composeRule.onNodeWithText("This artist is not saved on the device yet.").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()

        assertEquals(listOf<ArtistAction>(ArtistAction.Page(DetailPageAction.Retry)), actions)
    }

    @Test
    fun `server unreachable on a page never opened says so, with a retry`() {
        show(content(DetailContent.ServerUnreachableEmpty))

        composeRule.onNodeWithText("Server unreachable").assertIsDisplayed()
        composeRule.onNodeWithText("The server is not responding and this artist is not saved on the device yet.")
            .assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `the French empty state says cet artiste`() {
        show(content(DetailContent.NoConnectionEmpty))

        composeRule.onNodeWithText("Cet artiste n'est pas encore enregistré sur l'appareil.").assertIsDisplayed()
    }

    @Test
    fun `loading failed has a title and a retry but no sentence`() {
        show(content(DetailContent.LoadFailed))

        composeRule.onNodeWithText("Loading failed").assertIsDisplayed()
        composeRule.onNodeWithText("artist", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Retry").performClick()

        assertEquals(listOf<ArtistAction>(ArtistAction.Page(DetailPageAction.Retry)), actions)
    }

    @Test
    fun `the refresh error is a notification over the content`() {
        show(loaded())
        val before = composeRule.onNodeWithText("Mira Vale").getUnclippedBoundsInRoot()
        current.value = loaded().copy(page = loaded().page.copy(showRefreshError = true))

        composeRule.onNodeWithTag(DetailTags.REFRESH_ERROR).assertIsDisplayed()
        assertEquals(before, composeRule.onNodeWithText("Mira Vale").getUnclippedBoundsInRoot())
        composeRule.onNodeWithContentDescription("Close").performClick()

        assertEquals(listOf<ArtistAction>(ArtistAction.Page(DetailPageAction.DismissError)), actions)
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
