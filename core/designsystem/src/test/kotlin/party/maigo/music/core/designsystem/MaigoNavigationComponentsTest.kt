package party.maigo.music.core.designsystem

import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import party.maigo.music.core.designsystem.component.MaigoBottomBar
import party.maigo.music.core.designsystem.component.MaigoBottomBarItem
import party.maigo.music.core.designsystem.component.MaigoErrorNotification
import party.maigo.music.core.designsystem.component.MaigoNotificationHost
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MaigoNavigationComponentsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val noProgress = SemanticsMatcher("has progress") {
        it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo) != null
    }

    @Test
    fun notificationShowsActionsAndCloseWithoutProgress() {
        var actions = 0
        var closes = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoErrorNotification("Refresh failed", "Retry", onAction = { actions++ }, onDismiss = { closes++ })
            }
        }
        composeRule.onNodeWithText("Refresh failed").assertIsDisplayed()
        val live = composeRule.onNodeWithText("Refresh failed").fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.LiveRegion)
        assertEquals(LiveRegionMode.Polite, live)
        composeRule.onNodeWithText("Retry").assertHasClickAction().performClick()
        composeRule.onNodeWithContentDescription("Close").assertTouchWidthIsEqualTo(48.dp)
            .assertTouchHeightIsEqualTo(48.dp).performClick()
        assertEquals(1, actions)
        assertEquals(1, closes)
        composeRule.onAllNodes(noProgress).assertCountEquals(0)
    }

    @Test
    fun notificationIsAtLeast48dpHighAndInsetByTenDp() {
        composeRule.setContent {
            MaigoTheme {
                Box(Modifier.fillMaxSize()) {
                    MaigoErrorNotification("x", "Retry", {}, {}, Modifier.testTag("n"))
                }
            }
        }
        val bounds = composeRule.onNodeWithTag("n").getUnclippedBoundsInRoot()
        assertEquals(48.dp, bounds.bottom - bounds.top)
        val close = composeRule.onNodeWithContentDescription("Close").getUnclippedBoundsInRoot()
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        assertEquals(root.right - 10.dp, close.right)
    }

    @Test
    fun hostClosesAfterSixSecondsOfVirtualTime() {
        var closes by mutableIntStateOf(0)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MaigoTheme { MaigoNotificationHost(true, "Oops", "Retry", onAction = {}, onDismiss = { closes++ }) }
        }
        composeRule.mainClock.advanceTimeBy(5_900)
        assertEquals(0, closes)
        composeRule.mainClock.advanceTimeBy(200)
        assertEquals(1, closes)
    }

    @Test
    fun hostWaitsLongerWhenAccessibilityAsksFor() {
        var closes by mutableIntStateOf(0)
        val manager = object : AccessibilityManager {
            override fun calculateRecommendedTimeoutMillis(
                originalTimeoutMillis: Long,
                containsIcons: Boolean,
                containsText: Boolean,
                containsControls: Boolean
            ): Long {
                assertTrue(containsIcons && containsText && containsControls)
                return 12_000
            }
        }
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalAccessibilityManager provides manager) {
                MaigoTheme { MaigoNotificationHost(true, "Oops", "Retry", onAction = {}, onDismiss = { closes++ }) }
            }
        }
        composeRule.mainClock.advanceTimeBy(7_000)
        assertEquals(0, closes)
        composeRule.mainClock.advanceTimeBy(5_200)
        assertEquals(1, closes)
    }

    @Test
    fun hostDoesNotShiftTheContentBelow() {
        var visible by mutableStateOf(false)
        composeRule.setContent {
            MaigoTheme {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().testTag("content"))
                    MaigoNotificationHost(visible, "Oops", "Retry", onAction = {}, onDismiss = {})
                }
            }
        }
        val before = composeRule.onNodeWithTag("content").getUnclippedBoundsInRoot()
        visible = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Oops").assertIsDisplayed()
        assertEquals(before, composeRule.onNodeWithTag("content").getUnclippedBoundsInRoot())
        assertTrue(composeRule.onNodeWithText("Oops").getUnclippedBoundsInRoot().top < before.bottom)
        composeRule.onAllNodes(noProgress).assertCountEquals(0)
    }

    @Test
    fun hostRestartsItsTimerWhenTheTextChanges() {
        var closes by mutableIntStateOf(0)
        var text by mutableStateOf("One")
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MaigoTheme { MaigoNotificationHost(true, text, "Retry", onAction = {}, onDismiss = { closes++ }) }
        }
        composeRule.mainClock.advanceTimeBy(4_000)
        text = "Two"
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(5_000)
        assertEquals(0, closes)
        composeRule.mainClock.advanceTimeBy(1_500)
        assertEquals(1, closes)
    }

    @Test
    fun hostNeverDismissesWhileHidden() {
        var closes by mutableIntStateOf(0)
        var visible by mutableStateOf(false)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MaigoTheme { MaigoNotificationHost(visible, "Oops", "Retry", onAction = {}, onDismiss = { closes++ }) }
        }
        composeRule.mainClock.advanceTimeBy(10_000)
        assertEquals(0, closes)
        visible = true
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(3_000)
        visible = false
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(10_000)
        assertEquals(0, closes)
    }

    @Test
    fun hostKeepsTheLastTextWhileSlidingOut() {
        var visible by mutableStateOf(true)
        var text by mutableStateOf("Oops")
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MaigoTheme {
                Box(Modifier.fillMaxSize()) {
                    MaigoNotificationHost(visible, text, "Retry", onAction = {}, onDismiss = {})
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(500)
        visible = false
        text = ""
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(50)
        composeRule.onNodeWithText("Oops").assertExists()
    }

    @Test
    fun hostSlidesInWhenAnimationsAreOn() {
        var visible by mutableStateOf(false)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MaigoTheme {
                Box(Modifier.fillMaxSize()) {
                    MaigoNotificationHost(visible, "Oops", "Retry", onAction = {}, onDismiss = {})
                }
            }
        }
        visible = true
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        // The close target spans the whole 48dp notification height: its top is the notification top.
        assertTrue(composeRule.onNodeWithContentDescription("Close").getUnclippedBoundsInRoot().top < 0.dp)
        composeRule.mainClock.advanceTimeBy(400)
        val top = composeRule.onNodeWithContentDescription("Close").getUnclippedBoundsInRoot().top
        assertEquals(0f, top.value, 0.5f)
    }

    @Test
    fun longTabLabelEllipsizesOnOneLineAtLargeFontScale() {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.5f)) {
                MaigoTheme {
                    MaigoBottomBar(
                        persistentListOf(
                            MaigoBottomBarItem("Accueil", MaigoIcons.House, selected = true),
                            MaigoBottomBarItem("Recherche", MaigoIcons.Search, selected = false),
                            MaigoBottomBarItem("Bibliothèque", MaigoIcons.Library, selected = false),
                            MaigoBottomBarItem("Favoris", MaigoIcons.Heart, selected = false)
                        )
                    )
                }
            }
        }
        val node = composeRule.onNodeWithText("Bibliothèque")
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertEquals(1, layout.lineCount)
        assertTrue(layout.isLineEllipsized(0))
        node.assertIsDisplayed()
    }

    @Test
    fun hostShowsNothingWhenNotVisibleAndIsInstantWithoutAnimations() {
        Settings.Global.putFloat(
            RuntimeEnvironment.getApplication().contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f
        )
        var visible by mutableStateOf(false)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MaigoTheme {
                Box(Modifier.fillMaxSize()) {
                    MaigoNotificationHost(visible, "Oops", "Retry", onAction = {}, onDismiss = {})
                }
            }
        }
        composeRule.onNodeWithText("Oops").assertDoesNotExist()
        visible = true
        composeRule.waitForIdle()
        repeat(3) { composeRule.mainClock.advanceTimeByFrame() }
        composeRule.onNodeWithText("Oops").assertExists()
        val top = composeRule.onNodeWithText("Oops").getUnclippedBoundsInRoot().top
        assertTrue("top=$top", top >= 0.dp)
    }

    @Test
    fun fourTabsShareTheWidthAndAnnounceSelection() {
        val clicks = mutableListOf<String>()
        composeRule.setContent {
            MaigoTheme {
                MaigoBottomBar(
                    persistentListOf(
                        MaigoBottomBarItem("Home", MaigoIcons.House, selected = true) { clicks += "home" },
                        MaigoBottomBarItem("Search", MaigoIcons.Search, selected = false) { clicks += "search" },
                        MaigoBottomBarItem("Library", MaigoIcons.Library, selected = false) { clicks += "library" },
                        MaigoBottomBarItem("Favorites", MaigoIcons.Heart, selected = false) { clicks += "favorites" }
                    )
                )
            }
        }
        composeRule.onNodeWithText("Home").assertIsSelected()
        composeRule.onNodeWithText("Search").assertIsNotSelected()
        listOf("Home", "Search", "Library", "Favorites").forEach { label ->
            val role = composeRule.onNodeWithText(label).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role)
            assertEquals(androidx.compose.ui.semantics.Role.Tab, role)
        }
        val centers = listOf("Home", "Search", "Library", "Favorites").map {
            composeRule.onNodeWithText(it).getUnclippedBoundsInRoot().let { b -> (b.left + b.right) / 2 }
        }
        val gaps = centers.zipWithNext { a, b -> b - a }
        assertTrue(gaps.all { kotlin.math.abs((it - gaps.first()).value) < 1f })
        composeRule.onNodeWithText("Library").performClick()
        assertEquals(listOf("library"), clicks)
    }

    @Test
    fun everyIconIsBuilt() {
        val icons = listOf(
            MaigoIcons.Search, MaigoIcons.Library, MaigoIcons.Settings, MaigoIcons.Shuffle, MaigoIcons.Play,
            MaigoIcons.Download, MaigoIcons.MoreHorizontal, MaigoIcons.Pin, MaigoIcons.PinOff, MaigoIcons.User,
            MaigoIcons.Clock, MaigoIcons.Sliders, MaigoIcons.ArrowUpDown, MaigoIcons.LayoutGrid, MaigoIcons.List,
            MaigoIcons.ChevronRight, MaigoIcons.ExternalLink, MaigoIcons.Server, MaigoIcons.HardDrive,
            MaigoIcons.Info, MaigoIcons.Image, MaigoIcons.Database, MaigoIcons.Music, MaigoIcons.ListPlus,
            MaigoIcons.ListEnd, MaigoIcons.LogOut, MaigoIcons.Trash, MaigoIcons.Code, MaigoIcons.Scale,
            MaigoIcons.FileText, MaigoIcons.HeartFilled, MaigoIcons.PlayOutline
        )
        assertEquals(32, icons.map { it.name }.toSet().size)
        assertTrue(icons.all { it.defaultWidth == 24.dp && it.viewportWidth == 24f })
    }
}
