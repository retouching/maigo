package party.maigo.music.core.designsystem

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import party.maigo.music.core.designsystem.component.LOADING_BAR_TAG
import party.maigo.music.core.designsystem.component.MENU_HEADER_COVER_TAG
import party.maigo.music.core.designsystem.component.MENU_HEADER_TAG
import party.maigo.music.core.designsystem.component.MaigoBottomSheet
import party.maigo.music.core.designsystem.component.MaigoFilterChip
import party.maigo.music.core.designsystem.component.MaigoFilterGroup
import party.maigo.music.core.designsystem.component.MaigoFilterOption
import party.maigo.music.core.designsystem.component.MaigoFilterSheetContent
import party.maigo.music.core.designsystem.component.MaigoItemMenuCallbacks
import party.maigo.music.core.designsystem.component.MaigoItemMenuSheet
import party.maigo.music.core.designsystem.component.MaigoMenuArtist
import party.maigo.music.core.designsystem.component.MaigoSearchField
import party.maigo.music.core.designsystem.component.MaigoSortMenu
import party.maigo.music.core.designsystem.component.MaigoSwitch
import party.maigo.music.core.designsystem.component.SEARCH_FIELD_TAG
import party.maigo.music.core.designsystem.component.SHEET_HANDLE_TAG
import party.maigo.music.core.designsystem.component.SHEET_PANEL_TAG
import party.maigo.music.core.designsystem.component.SHEET_SCRIM_TAG
import party.maigo.music.core.designsystem.component.SORT_CHECK_TAG
import party.maigo.music.core.designsystem.component.SWITCH_TAG
import party.maigo.music.core.designsystem.theme.LocalAnimationsEnabled
import party.maigo.music.core.designsystem.theme.MaigoColors
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.library.ArtistLink
import party.maigo.music.core.model.library.ArtistRole
import party.maigo.music.core.model.library.MenuTarget

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp")
class MaigoSheetComponentsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val log = mutableListOf<String>()
    private var dismissals = 0

    private val callbacks = MaigoItemMenuCallbacks(
        onFavorite = { log += "favorite" },
        onPin = { log += "pin" },
        onGoToAlbum = { log += "album:$it" },
        onGoToArtist = { log += "artist:$it" },
        onDismiss = { dismissals++ }
    )

    private val track = MenuTarget.Track(
        id = "t1",
        title = "Streetlamps",
        artists = listOf(ArtistLink("a1", ArtistRole.ARTIST)),
        albumId = "al1",
        cover = null,
        favorite = false
    )
    private val album = MenuTarget.Album("al1", "Night Walk", "Mira Vale", "a1", null, favorite = false, pinned = false)
    private val artist = MenuTarget.Artist("a1", "Mira Vale", 4, null, favorite = true, pinned = false)
    private val playlist = MenuTarget.Playlist("p1", "Morning commute", "alice", 32, null, pinned = true)
    private val oneArtist = persistentListOf(MaigoMenuArtist("a1", "Mira Vale"))

    private fun showMenu(
        target: MenuTarget,
        subtitle: String,
        artists: kotlinx.collections.immutable.ImmutableList<MaigoMenuArtist> = persistentListOf()
    ) {
        composeRule.setContent {
            MaigoTheme { MaigoItemMenuSheet(target, subtitle, artists, callbacks) }
        }
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(
            text,
            useUnmergedTree = true
        ).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
            .action?.invoke(results)
        return results.first()
    }

    private fun SemanticsNodeInteraction.colors() = captureToImage().toPixelMap().let { map ->
        (0 until map.height).flatMap { y -> (0 until map.width).map { x -> map[x, y] } }.toSet()
    }

    private val playbackLabels = listOf("Play", "Shuffle", "Play next", "Add to queue")

    private fun disabled(vararg labels: String) = labels.forEach { composeRule.onNodeWithText(it).assertIsNotEnabled() }

    private fun absent(vararg labels: String) = labels.forEach { composeRule.onNodeWithText(it).assertDoesNotExist() }

    @Test
    fun `a track menu has play next, add to queue, favorite, download and go to`() {
        showMenu(track, "Mira Vale", oneArtist)
        composeRule.onNodeWithTag(MENU_HEADER_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("Streetlamps").assertIsDisplayed()
        composeRule.onNodeWithText("Mira Vale").assertIsDisplayed()
        disabled("Play next", "Add to queue", "Download")
        composeRule.onNodeWithText("Add to favorites").assertIsEnabled()
        composeRule.onNodeWithText("Go to album").assertIsEnabled()
        composeRule.onNodeWithText("Go to artist").assertIsEnabled()
        absent("Play", "Shuffle", "Pin", "Unpin", "Remove from favorites")
    }

    @Test
    fun `a favorite track offers to remove the favorite`() {
        showMenu(track.copy(favorite = true), "Mira Vale", oneArtist)
        composeRule.onNodeWithText("Remove from favorites").assertIsEnabled()
        absent("Add to favorites")
    }

    @Test
    fun `a track with several artists has one entry per artist and no go to artist`() {
        showMenu(
            track.copy(artists = listOf(ArtistLink("a1", ArtistRole.ARTIST), ArtistLink("a2", ArtistRole.ARTIST))),
            "Mira Vale, Nils Arden",
            persistentListOf(MaigoMenuArtist("a1", "Mira Vale"), MaigoMenuArtist("a2", "Nils Arden"))
        )
        absent("Go to artist")
        composeRule.onNodeWithText("Go to album").assertIsDisplayed()
        composeRule.onNodeWithText("Nils Arden", useUnmergedTree = false).performClick()
        assertEquals(listOf("artist:a2"), log)
        assertEquals(1, dismissals)
    }

    @Test
    fun `a track without album or artist hides the go to entries`() {
        showMenu(track.copy(albumId = null, artists = emptyList()), "", persistentListOf())
        absent("Go to album", "Go to artist")
    }

    @Test
    fun `an album menu has the four playback entries disabled, favorite, pin, download and go to artist`() {
        showMenu(album, "Mira Vale")
        disabled(*playbackLabels.toTypedArray(), "Download")
        composeRule.onNodeWithText("Add to favorites").assertIsEnabled()
        composeRule.onNodeWithText("Pin").assertIsEnabled()
        composeRule.onNodeWithText("Go to artist").assertIsEnabled()
        absent("Go to album", "Unpin")
    }

    @Test
    fun `a pinned favorite album shows unpin and remove from favorites`() {
        showMenu(album.copy(pinned = true, favorite = true), "Mira Vale")
        composeRule.onNodeWithText("Unpin").assertIsEnabled()
        composeRule.onNodeWithText("Remove from favorites").assertIsEnabled()
        absent("Pin", "Add to favorites")
    }

    @Test
    fun `an artist menu has no go to entries`() {
        showMenu(artist, "4 albums")
        disabled(*playbackLabels.toTypedArray(), "Download")
        composeRule.onNodeWithText("Remove from favorites").assertIsEnabled()
        composeRule.onNodeWithText("Pin").assertIsEnabled()
        absent("Go to album", "Go to artist")
        composeRule.onNodeWithText("4 albums").assertIsDisplayed()
    }

    @Test
    fun `a playlist menu has no favorite and shows the owner and count`() {
        showMenu(playlist, "alice, 32 tracks")
        disabled(*playbackLabels.toTypedArray(), "Download")
        composeRule.onNodeWithText("Unpin").assertIsEnabled()
        composeRule.onNodeWithText("alice, 32 tracks").assertIsDisplayed()
        absent("Add to favorites", "Remove from favorites", "Pin", "Go to album", "Go to artist")
    }

    @Test
    fun `disabled entries have no effect and the sheet stays open`() {
        showMenu(album, "Mira Vale")
        (playbackLabels + "Download").forEach { composeRule.onNodeWithText(it).performClick() }
        assertTrue(log.isEmpty())
        assertEquals(0, dismissals)
    }

    @Test
    fun `favorite and pin keep the sheet open and the entry changes in place`() {
        val target = mutableStateOf<MenuTarget>(album)
        composeRule.setContent {
            MaigoTheme { MaigoItemMenuSheet(target.value, "Mira Vale", persistentListOf(), callbacks) }
        }
        composeRule.onNodeWithText("Add to favorites").performClick()
        composeRule.onNodeWithText("Pin").performClick()
        assertEquals(listOf("favorite", "pin"), log)
        assertEquals(0, dismissals)
        target.value = album.copy(favorite = true, pinned = true)
        composeRule.onNodeWithText("Remove from favorites").assertIsDisplayed()
        composeRule.onNodeWithText("Unpin").assertIsDisplayed()
    }

    @Test
    fun `go to closes the sheet`() {
        showMenu(track, "Mira Vale", oneArtist)
        composeRule.onNodeWithText("Go to album").performClick()
        assertEquals(listOf("album:al1"), log)
        assertEquals(1, dismissals)
        composeRule.onNodeWithText("Go to artist").performClick()
        assertEquals(listOf("album:al1", "artist:a1"), log)
        assertEquals(2, dismissals)
    }

    @Test
    fun `entries are 52dp high, groups are split by a 1dp line with 4dp around, and the header by a line`() {
        showMenu(album, "Mira Vale")
        composeRule.onNodeWithText("Play").assertHeightIsEqualTo(52.dp)
        composeRule.onNodeWithText("Add to favorites").assertHeightIsEqualTo(52.dp)
        composeRule.onNodeWithTag(MENU_HEADER_COVER_TAG).assertWidthIsEqualTo(44.dp).assertHeightIsEqualTo(44.dp)
        val queue = composeRule.onNodeWithText("Add to queue").getUnclippedBoundsInRoot()
        val favorite = composeRule.onNodeWithText("Add to favorites").getUnclippedBoundsInRoot()
        assertEquals(9f, (favorite.top - queue.bottom).value, 0.01f)
        val pin = composeRule.onNodeWithText("Pin").getUnclippedBoundsInRoot()
        assertEquals(52f, (pin.top - favorite.top).value, 0.01f)
        val title = layoutOf("Night Walk").layoutInput.style
        assertEquals(14.sp, title.fontSize)
        assertEquals(FontWeight.Medium, title.fontWeight)
        assertEquals(12.sp, layoutOf("Mira Vale").layoutInput.style.fontSize)
        assertEquals(14.sp, layoutOf("Play").layoutInput.style.fontSize)
    }

    @Test
    fun `the artist header cover is round`() {
        showMenu(artist, "4 albums")
        val pixels = composeRule.onNodeWithTag(MENU_HEADER_COVER_TAG).captureToImage().toPixelMap()
        val corner = pixels[0, 0]
        val center = pixels[pixels.width / 2, pixels.height / 2]
        assertTrue(corner.alpha < 1f || corner != center)
    }

    @Test
    fun `disabled entries are drawn in placeholder and enabled ones in text`() {
        showMenu(album, "Mira Vale")
        val colors = MaigoColors()
        val download = composeRule.onNodeWithText("Download").colors()
        assertTrue(colors.placeholder in download)
        assertTrue(colors.text !in download && colors.textSecondary !in download)
        val pin = composeRule.onNodeWithText("Pin").colors()
        assertTrue(colors.text in pin && colors.textSecondary in pin)
        val favorite = composeRule.onNodeWithText("Add to favorites").colors()
        assertTrue(colors.primary !in favorite)
    }

    @Test
    fun `a favorite shows a primary heart`() {
        showMenu(artist, "4 albums")
        assertTrue(MaigoColors().primary in composeRule.onNodeWithText("Remove from favorites").colors())
    }

    @Test
    fun `the sheet closes with the scrim and with Back`() {
        composeRule.setContent {
            MaigoTheme { MaigoBottomSheet(onDismiss = { dismissals++ }) { Text("content") } }
        }
        composeRule.onNodeWithText("content").assertIsDisplayed()
        composeRule.onNodeWithTag(SHEET_HANDLE_TAG).assertWidthIsEqualTo(32.dp).assertHeightIsEqualTo(4.dp)
        composeRule.onNodeWithContentDescription("Close").assertHasScrimRole()
        composeRule.onNodeWithTag(SHEET_SCRIM_TAG).performClick()
        assertEquals(1, dismissals)
        pressBack()
        composeRule.waitForIdle()
        assertEquals(2, dismissals)
    }

    @Test
    @Config(qualifiers = "w411dp-h300dp")
    fun `tall content scrolls inside 90 percent of the screen height`() {
        composeRule.setContent {
            MaigoTheme {
                MaigoBottomSheet(onDismiss = {}) {
                    repeat(12) { Box(Modifier.height(40.dp)) { Text("line $it") } }
                }
            }
        }
        val panel = composeRule.onNodeWithTag(SHEET_PANEL_TAG).getUnclippedBoundsInRoot()
        assertEquals(270f, (panel.bottom - panel.top).value, 1f)
        composeRule.onNodeWithText("line 11").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `without animations the panel is there on the first frame`() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MaigoTheme {
                CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                    MaigoBottomSheet(onDismiss = {}) { Text("instant") }
                }
            }
        }
        composeRule.onNodeWithText("instant").assertIsDisplayed()
    }

    @Test
    fun `the panel has 28dp corners at the top only`() {
        composeRule.setContent { MaigoTheme { MaigoBottomSheet(onDismiss = {}) { Text("content") } } }
        val pixels = composeRule.onNodeWithTag(SHEET_PANEL_TAG).captureToImage().toPixelMap()
        val surface = MaigoColors().surface
        assertTrue(pixels[0, 0] != surface)
        assertTrue(pixels[pixels.width - 1, 0] != surface)
        assertEquals(surface, pixels[0, pixels.height - 1])
        assertEquals(surface, pixels[pixels.width - 1, pixels.height - 1])
        assertEquals(surface, pixels[pixels.width / 2, 0])
    }

    private fun pressBack() {
        val dialog = ShadowDialog.getLatestDialog()
        dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
    }

    private fun SemanticsNodeInteraction.assertHasScrimRole() {
        assertEquals(Role.Button, fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
    }

    @Test
    fun `the sort menu checks the selected option and closes on a choice`() {
        val picks = mutableListOf<Int>()
        composeRule.setContent {
            MaigoTheme {
                Box {
                    MaigoSortMenu(
                        options = persistentListOf("Relevance", "A-Z", "Year"),
                        selectedIndex = 2,
                        onSelect = { picks += it },
                        onDismiss = { dismissals++ }
                    )
                }
            }
        }
        composeRule.onNodeWithText("Sort by").assertIsDisplayed()
        assertEquals(11.sp, layoutOf("Sort by").layoutInput.style.fontSize)
        composeRule.onAllNodesWithTag(SORT_CHECK_TAG, useUnmergedTree = true).assertCountEquals(1)
        composeRule.onNodeWithText("Year").assertIsSelected().assertHeightIsEqualTo(44.dp)
        composeRule.onNodeWithText("A-Z").assertIsNotSelected().performClick()
        assertEquals(listOf(1), picks)
        assertEquals(1, dismissals)
        assertEquals(14.sp, layoutOf("A-Z").layoutInput.style.fontSize)
    }

    @Test
    fun `the switch is 40 by 24dp and toggles`() {
        val on = mutableStateOf(false)
        composeRule.setContent {
            MaigoTheme { MaigoSwitch(checked = on.value, onCheckedChange = { on.value = it }) }
        }
        composeRule.onNodeWithTag(SWITCH_TAG).assertWidthIsEqualTo(40.dp).assertHeightIsEqualTo(24.dp)
            .assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp).performClick()
        assertTrue(on.value)
    }

    @Test
    fun `the filter sheet clears, toggles favorites and multiple chips`() {
        val favorites = mutableStateOf(false)
        val selected = mutableStateOf(setOf("pop"))
        var cleared = 0
        composeRule.setContent {
            MaigoTheme {
                Box(Modifier.width(260.dp)) {
                    MaigoFilterSheetContent(
                        title = "Filters",
                        onClear = { cleared++ },
                        favoritesLabel = "Favorites only",
                        favoritesOnly = favorites.value,
                        onFavoritesChange = { favorites.value = it },
                        groups = persistentListOf(
                            MaigoFilterGroup(
                                label = "Genre",
                                options = persistentListOf(
                                    MaigoFilterOption("pop", "Pop", "pop" in selected.value),
                                    MaigoFilterOption("rock", "Rock", "rock" in selected.value),
                                    MaigoFilterOption("jazz", "Jazz", "jazz" in selected.value),
                                    MaigoFilterOption("electro", "Electro", "electro" in selected.value),
                                    MaigoFilterOption("synthwave", "Synthwave", "synthwave" in selected.value),
                                    MaigoFilterOption("classical", "Classical", "classical" in selected.value)
                                )
                            )
                        ),
                        onOptionToggle = { _, key ->
                            selected.value = if (key in selected.value) selected.value - key else selected.value + key
                        }
                    )
                }
            }
        }
        assertEquals(17.sp, layoutOf("Filters").layoutInput.style.fontSize)
        assertEquals(11.sp, layoutOf("Genre").layoutInput.style.fontSize)
        composeRule.onNodeWithText("Clear").performClick()
        assertEquals(1, cleared)
        composeRule.onNodeWithText("Favorites only").performClick()
        assertTrue(favorites.value)
        composeRule.onNodeWithTag(SWITCH_TAG, useUnmergedTree = true).assertWidthIsEqualTo(40.dp)
        composeRule.onNodeWithText("Pop").assertIsOn()
        composeRule.onNodeWithText("Rock").assertIsOff().performClick()
        composeRule.onNodeWithText("Pop").assertIsOn()
        composeRule.onNodeWithText("Rock").assertIsOn()
        composeRule.onNodeWithText("Pop").performClick()
        composeRule.onNodeWithText("Pop").assertIsOff()
        val tops = listOf("Pop", "Rock", "Jazz", "Electro", "Synthwave", "Classical").map {
            composeRule.onNodeWithText(it).getUnclippedBoundsInRoot()
        }
        assertTrue(tops.map { it.top }.toSet().size >= 2)
        assertTrue(tops.all { it.right <= 260.dp })
        assertTrue(tops.all { it.bottom - it.top == 30.dp })
    }

    @Test
    fun `the search field exposes the placeholder in its own node and hides the keyboard on Search`() {
        val hidden = mutableListOf<String>()
        val controller = object : SoftwareKeyboardController {
            override fun show() = Unit
            override fun hide() {
                hidden += "hide"
            }
        }
        var searches = 0
        composeRule.setContent {
            MaigoTheme {
                CompositionLocalProvider(LocalSoftwareKeyboardController provides controller) {
                    MaigoSearchField(TextFieldState(), "Tracks, artists, albums", onSearch = { searches++ })
                }
            }
        }
        val texts = composeRule.onNode(hasSetTextAction()).fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        assertTrue(texts.toString(), "Tracks, artists, albums" in texts)
        composeRule.onNode(hasSetTextAction()).performImeAction()
        assertEquals(listOf("hide"), hidden)
        assertEquals(1, searches)
    }

    @Test
    fun `an inert multi-select chip announces its checked state`() {
        composeRule.setContent {
            MaigoTheme {
                MaigoFilterChip("On", selected = true, multiSelect = true)
                MaigoFilterChip("Off", selected = false, multiSelect = true)
            }
        }
        composeRule.onNodeWithText("On").assertIsOn()
        composeRule.onNodeWithText("Off").assertIsOff()
    }

    @Test
    fun `the search field shows the cross only with text and the bar only while busy`() {
        val state = TextFieldState()
        val busy = mutableStateOf(false)
        var searches = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoSearchField(
                    state = state,
                    placeholder = "Tracks, artists, albums",
                    onSearch = { searches++ },
                    busy = busy.value
                )
            }
        }
        composeRule.onNodeWithTag(SEARCH_FIELD_TAG).assertHeightIsEqualTo(44.dp)
        composeRule.onNodeWithText("Tracks, artists, albums").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Clear").assertDoesNotExist()
        composeRule.onNodeWithTag(LOADING_BAR_TAG).assertDoesNotExist()
        composeRule.onNode(hasSetTextAction()).performTextInput("night")
        assertEquals("night", state.text.toString())
        composeRule.onNodeWithText("Tracks, artists, albums").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Clear").assertWidthIsEqualTo(36.dp).assertHeightIsEqualTo(36.dp)
            .assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
        composeRule.onNode(hasSetTextAction()).performImeAction()
        assertEquals(1, searches)
        busy.value = true
        composeRule.onNodeWithTag(LOADING_BAR_TAG).assertHeightIsEqualTo(2.dp)
        busy.value = false
        composeRule.onNodeWithTag(LOADING_BAR_TAG).assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Clear").performClick()
        assertEquals("", state.text.toString())
        composeRule.onNodeWithContentDescription("Clear").assertDoesNotExist()
    }

    @Test
    fun `a focus requester given to the search field focuses its text`() {
        val focus = FocusRequester()
        composeRule.setContent {
            MaigoTheme {
                MaigoSearchField(TextFieldState(), "Search settings", onSearch = {}, focusRequester = focus)
            }
        }
        composeRule.onNode(hasSetTextAction()).assertIsNotFocused()
        composeRule.runOnIdle { focus.requestFocus() }
        composeRule.onNode(hasSetTextAction()).assertIsFocused()
    }
}
