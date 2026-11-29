package party.maigo.music.feature.library.album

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
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import party.maigo.music.core.designsystem.component.MaigoMenuArtist
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.detail.Disc
import party.maigo.music.feature.library.detail.DetailContent
import party.maigo.music.feature.library.detail.DetailMenuUi
import party.maigo.music.feature.library.detail.DetailPageAction
import party.maigo.music.feature.library.detail.DetailPageState
import party.maigo.music.feature.library.detail.DetailTags
import party.maigo.music.feature.library.fakes.DetailFixtures.album
import party.maigo.music.feature.library.fakes.DetailFixtures.track

private const val DISC_TOP = 24f

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h2000dp")
class AlbumScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val actions = mutableListOf<AlbumAction>()
    private var backs = 0
    private val artists = mutableListOf<String>()
    private val albums = mutableListOf<String>()
    private lateinit var current: MutableState<AlbumUiState>

    private fun loaded(ui: AlbumUi = album().toUi()) = AlbumUiState(DetailPageState(DetailContent.Loaded(ui)))

    private fun content(content: DetailContent<AlbumUi>) = AlbumUiState(DetailPageState(content))

    private fun show(state: AlbumUiState) {
        current = mutableStateOf(state)
        composeRule.setContent {
            MaigoTheme {
                AlbumScreen(
                    state = current.value,
                    onAction = { actions += it },
                    onBack = { backs++ },
                    onOpenArtist = { artists += it },
                    onOpenAlbum = { albums += it }
                )
            }
        }
    }

    private fun multiDisc() = album(
        discs = listOf(
            Disc(1, listOf(track("t1", 1), track("t2", 2))),
            Disc(2, listOf(track("t3", 1), track("t4", 2)))
        )
    ).toUi()

    private fun isDisabled() = SemanticsMatcher.keyIsDefined(SemanticsProperties.Disabled)

    @Test
    fun `loading shows the skeleton and the back arrow`() {
        show(content(DetailContent.Loading))

        composeRule.onNodeWithContentDescription("Loading").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(1, backs)
    }

    @Test
    fun `the loaded album shows its header, the meta with commas, the tracks and the footer`() {
        show(loaded())

        composeRule.onNodeWithText("Les Heures Bleues").assertIsDisplayed()
        composeRule.onNodeWithText("2024, 12 tracks, 52 min").assertIsDisplayed()
        composeRule.onNodeWithText("Song t1").assertIsDisplayed()
        composeRule.onNodeWithText("Song t2").assertIsDisplayed()
        composeRule.onAllNodesWithText("3:42").assertCountEquals(2)
        composeRule.onNodeWithText("12 tracks, 52 min").assertIsDisplayed()
        composeRule.onAllNodesWithText("Disc", substring = true).assertCountEquals(0)
    }

    @Test
    fun `an album of more than an hour and of one track reads hours and the singular`() {
        show(loaded(album(songCount = 1, durationMs = (2 * 60 + 4) * 60_000L, year = null).toUi()))

        composeRule.onAllNodesWithText("1 track, 2 h 04 min").assertCountEquals(2)
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `the French meta reads titres and hours without min`() {
        show(loaded(album(durationMs = (2 * 60 + 4) * 60_000L).toUi()))

        composeRule.onNodeWithText("2024, 12 titres, 2 h 04").assertIsDisplayed()
    }

    @Test
    fun `the artist link opens the artist and the back arrow goes back`() {
        show(loaded())

        composeRule.onNodeWithText("Mira Vale").performClick()
        composeRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(listOf("ar-1"), artists)
        assertEquals(1, backs)
    }

    @Test
    fun `play, shuffle and download are there but disabled`() {
        show(loaded())

        composeRule.onNodeWithContentDescription("Play").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Shuffle").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Download").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Play").performClick()

        assertTrue(actions.isEmpty())
    }

    @Test
    fun `the header heart stars the album and the more button opens its menu`() {
        val ui = album().toUi()
        show(loaded(ui))

        composeRule.onNodeWithContentDescription("Add to favorites").performClick()
        composeRule.onAllNodesWithContentDescription("More actions")[0].performClick()

        assertEquals(listOf(AlbumAction.ToggleFavorite, AlbumAction.OpenMenu(ui.menu)), actions)
    }

    @Test
    fun `a tap on a track does nothing and its more button opens the track menu`() {
        val ui = album().toUi()
        show(loaded(ui))

        composeRule.onNodeWithText("Song t1").assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
        composeRule.onAllNodes(hasClickAction() and hasText("Song t1")).assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("More actions")[1].performClick()

        assertEquals(listOf<AlbumAction>(AlbumAction.OpenMenu((ui.rows.first() as AlbumRowUi.Track).menu)), actions)
    }

    @Test
    fun `several discs get a header each, with more room before the second one`() {
        show(loaded(multiDisc()))

        composeRule.onNodeWithText("Disc 1").assertIsDisplayed()
        composeRule.onNodeWithText("Disc 2").assertIsDisplayed()
        composeRule.onAllNodesWithText("1").assertCountEquals(2)
        composeRule.onAllNodesWithText("2").assertCountEquals(2)
        val previous = composeRule.onNodeWithText("Song t2").getUnclippedBoundsInRoot()
        val header = composeRule.onNodeWithText("Disc 2").getUnclippedBoundsInRoot()
        assertTrue((header.top - previous.bottom).value >= DISC_TOP)
    }

    @Test
    fun `a favorite waiting to be sent shows the clock on the header and on the row`() {
        show(
            loaded(
                album(
                    favorite = true,
                    pending = true,
                    discs = listOf(Disc(1, listOf(track("t1", 1, favorite = true, pending = true), track("t2", 2))))
                ).toUi()
            )
        )

        composeRule.onAllNodesWithContentDescription("Favorite waiting to be sent").assertCountEquals(2)
    }

    @Test
    fun `no connection on a page never opened says the album is not saved, with a retry`() {
        show(content(DetailContent.NoConnectionEmpty))

        composeRule.onNodeWithText("No connection").assertIsDisplayed()
        composeRule.onNodeWithText("This album is not saved on the device yet.").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()

        assertEquals(listOf<AlbumAction>(AlbumAction.Page(DetailPageAction.Retry)), actions)
    }

    @Test
    fun `server unreachable on a page never opened says so, with a retry`() {
        show(content(DetailContent.ServerUnreachableEmpty))

        composeRule.onNodeWithText("Server unreachable").assertIsDisplayed()
        composeRule.onNodeWithText("The server is not responding and this album is not saved on the device yet.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()

        assertEquals(listOf<AlbumAction>(AlbumAction.Page(DetailPageAction.Retry)), actions)
    }

    @Test
    fun `loading failed has a title, no sentence and a retry`() {
        show(content(DetailContent.LoadFailed))

        composeRule.onNodeWithText("Loading failed").assertIsDisplayed()
        composeRule.onNodeWithTag(DetailTags.EMPTY_STATE).assertIsDisplayed()
        composeRule.onNodeWithText("album", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("server", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("Retry").performClick()

        assertEquals(listOf<AlbumAction>(AlbumAction.Page(DetailPageAction.Retry)), actions)
    }

    @Test
    fun `the refresh error is a notification over the content with retry and close`() {
        show(loaded())
        val before = composeRule.onNodeWithText("Les Heures Bleues").getUnclippedBoundsInRoot()
        current.value = loaded().copy(page = loaded().page.copy(showRefreshError = true))

        composeRule.onNodeWithTag(DetailTags.REFRESH_ERROR).assertIsDisplayed()
        assertEquals(before, composeRule.onNodeWithText("Les Heures Bleues").getUnclippedBoundsInRoot())
        composeRule.onNodeWithText("Refresh failed").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()
        composeRule.onNodeWithContentDescription("Close").performClick()

        assertEquals(
            listOf(AlbumAction.Page(DetailPageAction.Retry), AlbumAction.Page(DetailPageAction.DismissError)),
            actions
        )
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

    @Test
    fun `the album menu lists playback disabled and acts on favorite, pin and the artist`() {
        val ui = album().toUi()
        show(loaded(ui).copy(menu = ui.menu))

        composeRule.onNodeWithText("Play next").assert(isDisabled())
        composeRule.onNodeWithText("Add to queue").assert(isDisabled())
        composeRule.onNodeWithText("Add to favorites").performClick()
        composeRule.onNodeWithText("Pin").performClick()
        composeRule.onNodeWithText("Go to artist").performClick()

        assertEquals(
            listOf(AlbumAction.MenuToggleFavorite, AlbumAction.MenuTogglePin, AlbumAction.CloseMenu),
            actions
        )
        assertEquals(listOf("ar-1"), artists)
    }

    @Test
    fun `a track menu with several artists names each and opens the album`() {
        val ui = album().toUi()
        val trackMenu = (ui.rows.first() as AlbumRowUi.Track).menu
        val menu = DetailMenuUi(
            target = trackMenu.target,
            subtitle = "Mira Vale, Nils Arden",
            artists = persistentListOf(MaigoMenuArtist("ar-1", "Mira Vale"), MaigoMenuArtist("ar-2", "Nils Arden"))
        )
        show(loaded(ui).copy(menu = menu))

        composeRule.onNodeWithText("Nils Arden").performClick()
        assertEquals(listOf("ar-2"), artists)
        current.value = loaded(ui).copy(menu = menu)
        composeRule.onNodeWithText("Go to album").performClick()

        assertEquals(listOf("al-1"), albums)
        composeRule.onAllNodesWithTag(DetailTags.REFRESH_ERROR).assertCountEquals(0)
    }
}
