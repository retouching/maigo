package party.maigo.music.core.designsystem

import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import party.maigo.music.core.designsystem.component.MaigoAlbumCard
import party.maigo.music.core.designsystem.component.MaigoArtistCard
import party.maigo.music.core.designsystem.component.MaigoBottomBar
import party.maigo.music.core.designsystem.component.MaigoBottomBarItem
import party.maigo.music.core.designsystem.component.MaigoConnectivityBanner
import party.maigo.music.core.designsystem.component.MaigoConnectivityState
import party.maigo.music.core.designsystem.component.MaigoEmptyState
import party.maigo.music.core.designsystem.component.MaigoFavoritesTile
import party.maigo.music.core.designsystem.component.MaigoFilterChip
import party.maigo.music.core.designsystem.component.MaigoFilterChipRow
import party.maigo.music.core.designsystem.component.MaigoGreetingTitle
import party.maigo.music.core.designsystem.component.MaigoQuickTile
import party.maigo.music.core.designsystem.component.MaigoSectionHeader
import party.maigo.music.core.designsystem.component.MaigoSkeleton
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoColors
import party.maigo.music.core.designsystem.theme.MaigoTheme

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MaigoHomeComponentsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val colors = MaigoColors()

    // Line heights (px at density 1) measured for Sora 700 at 26sp and 20sp: the resolved auto size is not
    // exposed by the layout input, the line height follows it.
    private companion object {
        const val SIZE_26_LINE = 33f
        const val SIZE_20_LINE = 25f
    }

    private fun layoutOf(tag: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
            .action?.invoke(results)
        return results.first()
    }

    private fun showGreeting(name: String, tag: String) = composeRule.setContent {
        MaigoTheme {
            Box(Modifier.width(280.dp)) {
                MaigoGreetingTitle("Bonjour", name, Modifier.testTag(tag))
            }
        }
    }

    @Test
    fun `greeting keeps 26sp for a short name on one line`() {
        showGreeting("alice", "g")

        val layout = layoutOf("g")
        assertEquals(SIZE_26_LINE, layout.getLineBottom(0), 0.5f)
        assertEquals(1, layout.lineCount)
        assertFalse(layout.isLineEllipsized(0))
    }

    @Test
    fun `greeting shrinks a medium name to fit on one line`() {
        showGreeting("jean-baptiste", "g")

        val layout = layoutOf("g")
        val line = layout.getLineBottom(0)
        assertTrue("line height $line is below the 26sp one", line < SIZE_26_LINE - 1f)
        assertTrue("line height $line is above the 20sp one", line > SIZE_20_LINE + 1f)
        assertEquals(1, layout.lineCount)
        assertFalse(layout.isLineEllipsized(0))
    }

    @Test
    fun `greeting stops at 20sp then ellipsizes a very long name`() {
        showGreeting("maximilien.delacroix-montbrun.de-la-tour-d-argent", "g")

        val layout = layoutOf("g")
        assertEquals(SIZE_20_LINE, layout.getLineBottom(0), 0.5f)
        assertEquals(1, layout.lineCount)
        assertTrue(layout.isLineEllipsized(0))
    }

    @Test
    fun `greeting colors only the name with primary`() {
        showGreeting("alice", "g")

        val text = composeRule.onNodeWithTag("g").fetchSemanticsNode().config[SemanticsProperties.Text].first()
        assertEquals("Bonjour alice", text.text)
        val span = text.spanStyles.single()
        assertEquals(colors.primary, span.item.color)
        assertEquals("alice", text.text.substring(span.start, span.end))
    }

    @Test
    fun `greeting is a heading`() {
        showGreeting("alice", "g")

        assertTrue(composeRule.onNodeWithTag("g").fetchSemanticsNode().config.contains(SemanticsProperties.Heading))
    }

    @Test
    fun `selected chip is selected and unselected is not`() {
        var clicks = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoFilterChipRow {
                    MaigoFilterChip("Tout", selected = true, onClick = { clicks++ })
                    MaigoFilterChip("Albums", selected = false, onClick = {})
                }
            }
        }

        composeRule.onNodeWithText("Tout").assertIsSelected()
        composeRule.onNodeWithText("Albums").assertIsNotSelected()
        composeRule.onNodeWithText("Tout").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun `quick tile cuts a long title with the same 8dp on both sides`() {
        composeRule.setContent {
            MaigoTheme {
                Box(Modifier.width(170.dp)) {
                    MaigoQuickTile(
                        title = "A very long playlist name that cannot fit on one line at all",
                        onClick = {},
                        modifier = Modifier.testTag("tile"),
                        cover = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("tile").assertHeightIsEqualTo(48.dp)
        val tile = composeRule.onNodeWithTag("tile").getUnclippedBoundsInRoot()
        val title = composeRule.onNodeWithText("A very long", substring = true, useUnmergedTree = true)
        val bounds = title.getUnclippedBoundsInRoot()
        assertEquals(56.dp.value, (bounds.left - tile.left).value, 0.6f)
        assertEquals(8.dp.value, (tile.right - bounds.right).value, 0.6f)
        val results = mutableListOf<TextLayoutResult>()
        title.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        assertEquals(1, results.first().lineCount)
        assertTrue(results.first().isLineEllipsized(0))
    }

    @Test
    fun `quick tile with a subtitle shows the title in bold and the artists under it, left aligned`() {
        composeRule.setContent {
            MaigoTheme {
                Box(Modifier.width(170.dp)) {
                    MaigoQuickTile(
                        title = "Marée Basse",
                        subtitle = "Lune Rousse",
                        modifier = Modifier.testTag("tile"),
                        cover = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("tile").assertHeightIsEqualTo(48.dp)
        val title = composeRule.onNodeWithText("Marée Basse", useUnmergedTree = true)
        val subtitle = composeRule.onNodeWithText("Lune Rousse", useUnmergedTree = true)
        val titleBounds = title.getUnclippedBoundsInRoot()
        val subtitleBounds = subtitle.getUnclippedBoundsInRoot()
        assertEquals(titleBounds.left.value, subtitleBounds.left.value, 0.6f)
        assertTrue(subtitleBounds.top >= titleBounds.bottom)
        val results = mutableListOf<TextLayoutResult>()
        title.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        assertEquals(13f, results.first().layoutInput.style.fontSize.value, 0.01f)
        assertEquals(FontWeight.Bold, results.first().layoutInput.style.fontWeight)
        val sub = mutableListOf<TextLayoutResult>()
        subtitle.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(sub)
        assertEquals(11f, sub.first().layoutInput.style.fontSize.value, 0.01f)
        assertEquals(colors.textSecondary, sub.first().layoutInput.style.color)
    }

    @Test
    fun `quick tile with only a long press has no click action nor button role, and announces the long press`() {
        val events = mutableListOf<String>()
        composeRule.setContent {
            MaigoTheme {
                MaigoQuickTile(
                    "Tile",
                    modifier = Modifier.testTag("tile"),
                    onLongClick = { events += "long" },
                    onLongClickLabel = "More"
                ) { Box(Modifier.fillMaxSize()) }
            }
        }

        composeRule.onNodeWithTag("tile").performClick()
        assertEquals(emptyList<String>(), events)
        composeRule.onNodeWithTag("tile").performTouchInput { longClick() }
        assertEquals(listOf("long"), events)
        val config = composeRule.onNodeWithTag("tile").fetchSemanticsNode().config
        assertEquals("More", config[SemanticsActions.OnLongClick].label)
        assertNull(config.getOrNull(SemanticsProperties.Role))
        composeRule.onNodeWithTag("tile").assertHasNoClickAction()
    }

    @Test
    fun `favorites tile shows its title and clicks`() {
        var clicks = 0
        composeRule.setContent {
            MaigoTheme { MaigoFavoritesTile("Favoris", onClick = { clicks++ }, modifier = Modifier.testTag("fav")) }
        }

        composeRule.onNodeWithTag("fav").assertHeightIsEqualTo(48.dp).performClick()
        composeRule.onNodeWithText("Favoris").assertExists()
        assertEquals(1, clicks)
    }

    @Test
    fun `album card is 128dp wide with a one line title and subtitle`() {
        composeRule.setContent {
            MaigoTheme {
                MaigoAlbumCard(
                    title = "A long album title that has to be cut somewhere",
                    subtitle = "An artist with a very long name too",
                    onClick = {},
                    modifier = Modifier.testTag("card"),
                    cover = { Box(Modifier.fillMaxSize()) }
                )
            }
        }

        val card = composeRule.onNodeWithTag("card").getUnclippedBoundsInRoot()
        assertEquals(128f, (card.right - card.left).value, 0.6f)
        listOf("A long album", "An artist").forEach {
            val results = mutableListOf<TextLayoutResult>()
            composeRule.onNodeWithText(it, substring = true, useUnmergedTree = true).fetchSemanticsNode()
                .config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            assertEquals(1, results.first().lineCount)
            assertTrue(results.first().isLineEllipsized(0))
        }
    }

    @Test
    fun `tiles and cards without a click action are inert, with one they click`() {
        composeRule.setContent {
            MaigoTheme {
                Box {
                    MaigoQuickTile("Tile", modifier = Modifier.testTag("tile")) { Box(Modifier.fillMaxSize()) }
                    MaigoFavoritesTile("Fav", modifier = Modifier.testTag("fav"))
                    MaigoAlbumCard("Card", "Artist", modifier = Modifier.testTag("card")) {
                        Box(Modifier.fillMaxSize())
                    }
                    MaigoQuickTile("Live", onClick = {}, modifier = Modifier.testTag("live")) {
                        Box(Modifier.fillMaxSize())
                    }
                }
            }
        }

        listOf("tile", "fav", "card").forEach { composeRule.onNodeWithTag(it).assertHasNoClickAction() }
        composeRule.onNodeWithTag("live").assertHasClickAction()
    }

    @Test
    fun `a long press calls onLongClick and is announced with its label, a tap still clicks`() {
        val events = mutableListOf<String>()
        composeRule.setContent {
            MaigoTheme {
                Column {
                    MaigoAlbumCard(
                        "Card",
                        "Artist",
                        modifier = Modifier.testTag("card"),
                        onClick = { events += "card-tap" },
                        onLongClick = { events += "card-long" },
                        onLongClickLabel = "More"
                    ) { Box(Modifier.fillMaxSize()) }
                    MaigoQuickTile(
                        "Tile",
                        modifier = Modifier.testTag("tile"),
                        onClick = { events += "tile-tap" },
                        onLongClick = { events += "tile-long" },
                        onLongClickLabel = "More"
                    ) { Box(Modifier.fillMaxSize()) }
                    MaigoArtistCard(
                        "Artist",
                        cover = { Box(Modifier.fillMaxSize()) },
                        modifier = Modifier.testTag("artist"),
                        onClick = { events += "artist-tap" },
                        onLongClick = { events += "artist-long" },
                        onLongClickLabel = "More"
                    )
                }
            }
        }

        listOf("card", "tile", "artist").forEach { tag ->
            composeRule.onNodeWithTag(tag).performTouchInput { longClick() }
            composeRule.onNodeWithTag(tag).performClick()
            assertEquals(
                "More",
                composeRule.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsActions.OnLongClick].label
            )
        }
        assertEquals(
            listOf("card-long", "card-tap", "tile-long", "tile-tap", "artist-long", "artist-tap"),
            events
        )
    }

    @Test
    fun `a card without a long press has no long click action`() {
        composeRule.setContent {
            MaigoTheme {
                MaigoAlbumCard("Card", "Artist", modifier = Modifier.testTag("card"), onClick = {}) {
                    Box(Modifier.fillMaxSize())
                }
            }
        }

        assertTrue(
            composeRule.onNodeWithTag("card").fetchSemanticsNode().config.getOrNull(SemanticsActions.OnLongClick) ==
                null
        )
    }

    @Test
    fun `section header is a heading`() {
        composeRule.setContent { MaigoTheme { MaigoSectionHeader("Récents", Modifier.testTag("h")) } }

        val node = composeRule.onNodeWithTag("h").fetchSemanticsNode()
        assertTrue(node.config.contains(SemanticsProperties.Heading))
    }

    @Test
    fun `banner shows nothing when hidden`() {
        composeRule.setContent {
            MaigoTheme {
                MaigoConnectivityBanner(
                    MaigoConnectivityState.Hidden,
                    "Hors connexion",
                    "Serveur injoignable",
                    "Connexion rétablie",
                    "Serveur de nouveau joignable"
                )
            }
        }

        composeRule.onNodeWithText("Hors connexion").assertDoesNotExist()
        composeRule.onNodeWithText("Connexion rétablie").assertDoesNotExist()
    }

    @Test
    fun `banner shows the offline then the back online state`() {
        var state by mutableStateOf(MaigoConnectivityState.NoConnection)
        composeRule.setContent {
            MaigoTheme {
                MaigoConnectivityBanner(
                    state,
                    "Hors connexion",
                    "Serveur injoignable",
                    "Connexion rétablie",
                    "Serveur de nouveau joignable",
                    Modifier.testTag("b")
                )
            }
        }

        val offline = composeRule.onNodeWithText("Hors connexion").fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, offline.config.getOrNull(SemanticsProperties.LiveRegion))
        composeRule.onNodeWithTag("b").assertHeightIsEqualTo(26.dp)
        composeRule.onNodeWithText("Connexion rétablie").assertDoesNotExist()

        state = MaigoConnectivityState.BackOnline
        composeRule.waitForIdle()

        val online = composeRule.onNodeWithText("Connexion rétablie").fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, online.config.getOrNull(SemanticsProperties.LiveRegion))
        composeRule.onNodeWithText("Hors connexion").assertDoesNotExist()
    }

    @Test
    fun `banner paints surfaceHigh offline and successSurface back online`() {
        var state by mutableStateOf(MaigoConnectivityState.NoConnection)
        composeRule.setContent {
            MaigoTheme {
                Box(Modifier.drawBehind { redraw }) {
                    MaigoConnectivityBanner(state, "off", "srv", "on", "srv on", Modifier.testTag("b"))
                }
            }
        }

        assertEdgePixel("b", colors.surfaceHigh)
        state = MaigoConnectivityState.BackOnline
        composeRule.waitForIdle()
        assertEdgePixel("b", colors.successSurface)
    }

    @Test
    fun `banner shows each state with its own text and keeps the strip height`() {
        var state by mutableStateOf(MaigoConnectivityState.ServerUnreachable)
        composeRule.setContent {
            MaigoTheme {
                Box(Modifier.drawBehind { redraw }) {
                    MaigoConnectivityBanner(state, "no net", "no srv", "net back", "srv back", Modifier.testTag("b"))
                }
            }
        }
        composeRule.onNodeWithText("no srv").assertIsDisplayed()
        composeRule.onNodeWithTag("b").assertHeightIsEqualTo(26.dp)
        composeRule.waitForIdle()
        assertEdgePixel("b", colors.surfaceHigh)

        state = MaigoConnectivityState.NoConnection
        composeRule.waitForIdle()
        composeRule.onNodeWithText("no net").assertIsDisplayed()
        composeRule.onNodeWithText("no srv").assertDoesNotExist()

        state = MaigoConnectivityState.ServerBackOnline
        composeRule.waitForIdle()
        composeRule.onNodeWithText("srv back").assertIsDisplayed()
        assertEdgePixel("b", colors.successSurface)

        state = MaigoConnectivityState.BackOnline
        composeRule.waitForIdle()
        composeRule.onNodeWithText("net back").assertIsDisplayed()
    }

    @Test
    fun `the server off icon is a 24dp stroked vector`() {
        assertEquals(24f, MaigoIcons.ServerOff.defaultWidth.value)
        assertEquals(24f, MaigoIcons.ServerOff.defaultHeight.value)
    }

    /** Bumped to request a new frame when a capture comes back blank. */
    private var redraw by mutableIntStateOf(0)

    /**
     * Robolectric can hand back the blank window before the first frame reaches the surface, and nothing asks for
     * another one: request a frame until the expected color shows up instead of sampling once.
     */
    private fun assertEdgePixel(tag: String, expected: Color) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            (edgePixel(tag) == expected).also { if (!it) redraw++ }
        }
        assertEquals(expected, edgePixel(tag))
    }

    private fun edgePixel(tag: String): Color {
        val image = composeRule.onNodeWithTag(tag).captureToImage().toPixelMap()
        return image[2, 2]
    }

    @Test
    fun `empty state shows icon title body and an optional action`() {
        var clicks = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoEmptyState(
                    icon = MaigoIcons.Disc,
                    title = "Bibliothèque vide",
                    body = "Aucune musique sur le serveur pour l'instant.",
                    actionLabel = "Actualiser",
                    onAction = { clicks++ }
                )
            }
        }

        composeRule.onNodeWithText("Bibliothèque vide").assertExists()
        composeRule.onNodeWithText("Aucune musique sur le serveur pour l'instant.").assertExists()
        composeRule.onNodeWithText("Actualiser").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun `empty state without body or action shows only the title`() {
        composeRule.setContent { MaigoTheme { MaigoEmptyState(MaigoIcons.WifiOff, "Pas de connexion") } }

        composeRule.onNodeWithText("Pas de connexion").assertExists()
        composeRule.onNodeWithText("Actualiser").assertDoesNotExist()
    }

    @Test
    fun `bottom bar marks the active tab and clicks`() {
        var clicks = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoBottomBar(
                    persistentListOf(MaigoBottomBarItem("Accueil", MaigoIcons.House, selected = true) { clicks++ })
                )
            }
        }

        composeRule.onNodeWithText("Accueil").assertIsSelected().performClick()
        assertEquals(1, clicks)
    }

    private fun showSkeleton() {
        composeRule.mainClock.autoAdvance = false
        setSkeletonContent()
    }

    private fun setSkeletonContent() = composeRule.setContent {
        MaigoTheme { MaigoSkeleton(Modifier.width(120.dp).testTag("sk").fillMaxSize(), RectangleShape) }
    }

    private fun skeletonFrames(): Pair<List<Color>, List<Color>> {
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.mainClock.advanceTimeByFrame()
        val first = composeRule.onNodeWithTag("sk").captureToImage().toPixelMap().let { row(it) }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.mainClock.advanceTimeByFrame()
        val second = composeRule.onNodeWithTag("sk").captureToImage().toPixelMap().let { row(it) }
        return first to second
    }

    private fun row(map: PixelMap) = (0 until map.width step 4).map { map[it, map.height / 2] }

    @Test
    fun `skeleton shimmers when animations are on`() {
        showSkeleton()

        val (first, second) = skeletonFrames()

        assertNotEquals(first, second)
    }

    @Test
    fun `skeleton stays still when the animation scale is zero`() {
        Settings.Global.putFloat(
            RuntimeEnvironment.getApplication().contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f
        )
        showSkeleton()

        val (first, second) = skeletonFrames()

        assertEquals(first, second)
        assertTrue(first.distinct().size > 1)
    }
}
