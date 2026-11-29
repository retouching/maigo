package party.maigo.music.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import party.maigo.music.core.designsystem.component.LIST_ROW_COVER_TAG
import party.maigo.music.core.designsystem.component.LIST_ROW_TAG
import party.maigo.music.core.designsystem.component.MaigoArtistCard
import party.maigo.music.core.designsystem.component.MaigoDecadeCard
import party.maigo.music.core.designsystem.component.MaigoGridCard
import party.maigo.music.core.designsystem.component.MaigoListRow
import party.maigo.music.core.designsystem.component.MaigoToolIconPill
import party.maigo.music.core.designsystem.component.MaigoToolPill
import party.maigo.music.core.designsystem.component.TOOL_PILL_TAG
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoColors
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MaigoListComponentsTest {
    @get:Rule
    val composeRule = createComposeRule()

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

    @Test
    fun `a list row is 60dp high with a 48dp cover and a 48dp more button`() {
        var more = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoListRow(
                    title = "Night Walk",
                    subtitle = "Mira Vale, 2024",
                    cover = { Box(Modifier.size(48.dp).testTag("cv")) },
                    onMoreClick = { more++ }
                )
            }
        }
        composeRule.onNodeWithTag(LIST_ROW_TAG).assertHeightIsEqualTo(60.dp)
        composeRule.onNodeWithTag(LIST_ROW_COVER_TAG, useUnmergedTree = true)
            .assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        composeRule.onNodeWithText("Night Walk").assertIsDisplayed()
        composeRule.onNodeWithText("Mira Vale, 2024").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("More actions").assertTouchWidthIsEqualTo(48.dp)
            .assertTouchHeightIsEqualTo(48.dp).performClick()
        assertEquals(1, more)
        val title = layoutOf("Night Walk").layoutInput.style
        assertEquals(14.sp, title.fontSize)
        assertEquals(FontWeight.Medium, title.fontWeight)
        assertEquals(12.sp, layoutOf("Mira Vale, 2024").layoutInput.style.fontSize)
    }

    @Test
    fun `a long title and subtitle stay on one line`() {
        composeRule.setContent {
            MaigoTheme {
                Box(Modifier.width(240.dp)) {
                    MaigoListRow(
                        title = "A very long album title that cannot fit on one single line of this narrow row",
                        subtitle = "A very long subtitle that cannot fit on one single line of this narrow row either",
                        cover = {},
                        onMoreClick = {}
                    )
                }
            }
        }
        assertEquals(
            1,
            layoutOf("A very long album title that cannot fit on one single line of this narrow row").lineCount
        )
        assertTrue(
            layoutOf("A very long subtitle that cannot fit on one single line of this narrow row either")
                .hasVisualOverflow
        )
    }

    @Test
    fun `trailing content replaces the more button and a row without click is inert`() {
        composeRule.setContent {
            MaigoTheme {
                MaigoListRow(
                    title = "Recent",
                    subtitle = null,
                    cover = {},
                    trailing = { Text("end") }
                )
            }
        }
        composeRule.onNodeWithText("end").assertIsDisplayed()
        composeRule.onNodeWithTag(LIST_ROW_TAG).assertHeightIsEqualTo(60.dp)
        composeRule.onNodeWithContentDescription("More actions").assertDoesNotExist()
        composeRule.onNodeWithText("Recent").assertHasNoClickAction()
    }

    @Test
    fun `a list row with a click is clickable`() {
        var clicks = 0
        composeRule.setContent {
            MaigoTheme { MaigoListRow(title = "Recent", subtitle = "x", cover = {}, onClick = { clicks++ }) }
        }
        composeRule.onNodeWithText("Recent").assertHasClickAction().performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun `a grid card gives its cover the full cell width and puts the title 8dp under it`() {
        var coverSize: Dp = Dp.Unspecified
        composeRule.setContent {
            MaigoTheme {
                Box(Modifier.width(160.dp)) {
                    MaigoGridCard(
                        title = "Salt and Copper",
                        subtitle = "Mira Vale",
                        cover = { size ->
                            coverSize = size
                            Box(Modifier.size(size).testTag("cv"))
                        }
                    )
                }
            }
        }
        assertEquals(160.dp, coverSize)
        val cover = composeRule.onNodeWithTag("cv").getUnclippedBoundsInRoot()
        val title = composeRule.onNodeWithText("Salt and Copper").getUnclippedBoundsInRoot()
        assertEquals(8f, (title.top - cover.bottom).value, 0.01f)
        val style = layoutOf("Salt and Copper").layoutInput.style
        assertEquals(13.sp, style.fontSize)
        assertEquals(FontWeight.Medium, style.fontWeight)
        assertEquals(12.sp, layoutOf("Mira Vale").layoutInput.style.fontSize)
    }

    @Test
    fun `a grid card is clickable only with a click`() {
        var clicks = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoGridCard(
                    title = "Clickable",
                    subtitle = "a",
                    cover = {},
                    onClick = { clicks++ },
                    modifier = Modifier.width(100.dp)
                )
            }
        }
        composeRule.onNodeWithText("Clickable").assertHasClickAction().performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun `the artist card is a 104dp round cover with the name under it`() {
        composeRule.setContent {
            MaigoTheme {
                MaigoArtistCard(
                    name = "Mira Vale",
                    cover = { Box(Modifier.size(104.dp).testTag("cv")) },
                    onClick = {}
                )
            }
        }
        composeRule.onNodeWithTag("cv", useUnmergedTree = true)
            .assertWidthIsEqualTo(104.dp).assertHeightIsEqualTo(104.dp)
        composeRule.onNodeWithText("Mira Vale").assertIsDisplayed()
    }

    @Test
    fun `the decade card is 128 by 72dp with a Sora 16sp title`() {
        composeRule.setContent {
            MaigoTheme {
                MaigoDecadeCard(
                    title = "2020s",
                    placeholder = coverPlaceholderFor("decade-2020"),
                    onClick = {},
                    modifier = Modifier.testTag("dec")
                )
            }
        }
        composeRule.onNodeWithTag(
            "dec"
        ).assertWidthIsEqualTo(128.dp).assertHeightIsEqualTo(72.dp).assertHasClickAction()
        val style = layoutOf("2020s").layoutInput.style
        assertEquals(16.sp, style.fontSize)
        assertEquals(FontWeight.Bold, style.fontWeight)
        val dec = composeRule.onNodeWithTag("dec").getUnclippedBoundsInRoot()
        val text = composeRule.onNodeWithText("2020s", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(12f, (text.left - dec.left).value, 0.01f)
        assertEquals(10f, (dec.bottom - text.bottom).value, 0.01f)
    }

    @Test
    fun `a tool pill is 30dp high, 48dp to touch, and shows the count only when active`() {
        val active = mutableStateOf(false)
        var clicks = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoToolPill(
                    label = "Filters",
                    icon = MaigoIcons.Sliders,
                    active = active.value,
                    count = if (active.value) 2 else null,
                    onClick = { clicks++ }
                )
            }
        }
        composeRule.onNodeWithTag(TOOL_PILL_TAG).assertHeightIsEqualTo(30.dp).assertTouchHeightIsEqualTo(48.dp)
            .performClick()
        assertEquals(1, clicks)
        composeRule.onNodeWithText("2").assertDoesNotExist()
        val idle = composeRule.onNodeWithTag(TOOL_PILL_TAG).colors()
        active.value = true
        composeRule.onNodeWithText("2").assertIsDisplayed()
        val on = composeRule.onNodeWithTag(TOOL_PILL_TAG).colors()
        val colors = MaigoColors()
        assertTrue(colors.surface in idle && colors.primary !in idle)
        assertTrue(colors.primary in on && colors.onPrimary in on)
        assertEquals(12.5.sp, layoutOf("Filters").layoutInput.style.fontSize)
        assertEquals(FontWeight.Medium, layoutOf("Filters").layoutInput.style.fontWeight)
        assertEquals(10.5.sp, layoutOf("2").layoutInput.style.fontSize)
    }

    @Test
    fun `an icon-only tool pill is 30 by 30dp inside a 48dp area`() {
        var clicks = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoToolIconPill(
                    icon = MaigoIcons.LayoutGrid,
                    contentDescription = "Grid view",
                    active = false,
                    onClick = { clicks++ }
                )
            }
        }
        composeRule.onNodeWithContentDescription("Grid view").assertWidthIsEqualTo(30.dp).assertHeightIsEqualTo(30.dp)
            .assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp).performClick()
        assertEquals(1, clicks)
    }
}
