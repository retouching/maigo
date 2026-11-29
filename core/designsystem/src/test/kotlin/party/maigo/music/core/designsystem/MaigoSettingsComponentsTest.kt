package party.maigo.music.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import party.maigo.music.core.designsystem.component.ACCOUNT_AVATAR_TAG
import party.maigo.music.core.designsystem.component.ACCOUNT_MARK_TAG
import party.maigo.music.core.designsystem.component.GROUP_HEADER_TAG
import party.maigo.music.core.designsystem.component.JUMP_BUTTON_TAG
import party.maigo.music.core.designsystem.component.JUMP_ROW_TAG
import party.maigo.music.core.designsystem.component.MaigoAccountHeader
import party.maigo.music.core.designsystem.component.MaigoHighlightedText
import party.maigo.music.core.designsystem.component.MaigoJumpItem
import party.maigo.music.core.designsystem.component.MaigoJumpRow
import party.maigo.music.core.designsystem.component.MaigoSettingsCard
import party.maigo.music.core.designsystem.component.MaigoSettingsGroupHeader
import party.maigo.music.core.designsystem.component.MaigoSettingsRow
import party.maigo.music.core.designsystem.component.MaigoSettingsTrailing
import party.maigo.music.core.designsystem.component.SETTINGS_ROW_TAG
import party.maigo.music.core.designsystem.component.SETTINGS_TRAILING_TAG
import party.maigo.music.core.designsystem.component.highlightRanges
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.LocalAnimationsEnabled
import party.maigo.music.core.designsystem.theme.MaigoColors
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.designsystem.theme.MaigoTypography

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MaigoSettingsComponentsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val colors = MaigoColors()

    private fun layoutOf(text: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(text, useUnmergedTree = true).performSemanticsActionGet(layouts)
        return layouts.single()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.performSemanticsActionGet(
        out: MutableList<TextLayoutResult>
    ) {
        val action = fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
        action?.invoke(out)
    }

    private fun pixelAt(tag: String, x: Int, y: Int, index: Int = 0): Color =
        composeRule.onAllNodesWithTag(tag)[index].captureToImage().toPixelMap()[x, y]

    private fun jumpRow(selected: Int, onSearch: () -> Unit = {}, clicks: MutableList<Int> = mutableListOf()) {
        composeRule.setContent {
            MaigoTheme {
                MaigoJumpRow(
                    items = persistentListOf(
                        MaigoJumpItem(MaigoIcons.Server, "Server", selected == 0) { clicks += 0 },
                        MaigoJumpItem(MaigoIcons.HardDrive, "Storage", selected == 1) { clicks += 1 },
                        MaigoJumpItem(MaigoIcons.Info, "About", selected == 2) { clicks += 2 }
                    ),
                    searchDescription = "Search settings",
                    onSearchClick = onSearch
                )
            }
        }
    }

    @Test
    fun `jump row is a 3dp padded surface track of 40 by 34 buttons and an 8dp gap before the magnifier`() {
        jumpRow(selected = 0)
        // 4 buttons of 40, 2 gaps of 2 between the sections, 8 before the magnifier, 3 each side.
        composeRule.onNodeWithTag(JUMP_ROW_TAG).assertWidthIsEqualTo(178.dp).assertHeightIsEqualTo(40.dp)
        val buttons = composeRule.onAllNodesWithTag(JUMP_BUTTON_TAG)
        (0..2).forEach { buttons[it].assertWidthIsEqualTo(40.dp).assertHeightIsEqualTo(34.dp) }
        val left = (0..2).map { buttons[it].getBoundsInRoot().left }
        assertEquals(left[0] + 42.dp, left[1])
        assertEquals(left[1] + 42.dp, left[2])
        val magnifier = composeRule.onNodeWithContentDescription("Search settings")
        assertEquals(left[2] + 40.dp + 8.dp, magnifier.getBoundsInRoot().left)
        val track = composeRule.onNodeWithTag(JUMP_ROW_TAG).getBoundsInRoot()
        assertEquals(3.dp, buttons[0].getBoundsInRoot().left - track.left)
    }

    @Test
    fun `the active jump button is surfaceHigh and the others are the surface track`() {
        jumpRow(selected = 1)
        assertEquals(colors.surface, pixelAt(JUMP_ROW_TAG, 1, 20))
        assertEquals(colors.surfaceHigh, pixelAt(JUMP_BUTTON_TAG, 20, 3, index = 1))
        assertEquals(colors.surface, pixelAt(JUMP_BUTTON_TAG, 20, 3, index = 0))
        // The pill radius is 17dp: the corner of the button shows the track, not surfaceHigh.
        assertEquals(colors.surface, pixelAt(JUMP_BUTTON_TAG, 0, 0, index = 1))
    }

    @Test
    fun `jump buttons are tabs with a selected state, 48dp to touch, and the magnifier reaches the callback`() {
        var searches = 0
        val clicks = mutableListOf<Int>()
        jumpRow(selected = 2, onSearch = { searches++ }, clicks = clicks)
        composeRule.onNodeWithContentDescription("Server").assertIsNotSelected().assertHasClickAction()
            .assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
        composeRule.onNodeWithContentDescription("About").assertIsSelected()
        val role = composeRule.onNodeWithContentDescription("Storage").fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.Role)
        assertEquals(Role.Tab, role)
        composeRule.onNodeWithContentDescription("Storage").performClick()
        composeRule.onNodeWithContentDescription("Search settings").assertHasClickAction()
            .assertTouchWidthIsEqualTo(48.dp).performClick()
        assertEquals(listOf(1), clicks)
        assertEquals(1, searches)
    }

    @Test
    fun `group header is a 14dp icon and a 12sp 500 secondary label, 4dp in and 8dp above the card`() {
        composeRule.setContent {
            MaigoTheme { MaigoSettingsGroupHeader(icon = MaigoIcons.Info, label = "Application") }
        }
        val style = layoutOf("Application").layoutInput.style
        assertEquals(12.sp, style.fontSize)
        assertEquals(FontWeight.Medium, style.fontWeight)
        assertEquals(colors.textSecondary, style.color)
        val header = composeRule.onNodeWithTag(GROUP_HEADER_TAG)
        // The line (at least the 14dp icon) plus 8dp below it.
        val text = composeRule.onNodeWithText("Application", useUnmergedTree = true).getBoundsInRoot()
        val line = text.bottom - text.top
        header.assertHeightIsEqualTo(maxOf(line, 14.dp) + 8.dp)
        val icon = composeRule.onNodeWithTag("group-icon", useUnmergedTree = true)
        assertEquals(4.dp, icon.getBoundsInRoot().left)
        icon.assertWidthIsEqualTo(14.dp).assertHeightIsEqualTo(14.dp)
        assertEquals(24.dp, text.left)
    }

    @Test
    fun `a row shows its label, its value, and is clickable only with a callback`() {
        var clicks = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoSettingsCard {
                    MaigoSettingsRow(
                        icon = MaigoIcons.Info,
                        label = "Version",
                        supporting = "Build",
                        value = "0.4.0",
                        onClick = { clicks++ }
                    )
                    MaigoSettingsRow(icon = MaigoIcons.Scale, label = "Licence", value = "Apache 2.0")
                    MaigoSettingsRow(
                        icon = MaigoIcons.FileText,
                        label = "Open source",
                        trailing = MaigoSettingsTrailing.Chevron,
                        onClick = {}
                    )
                    MaigoSettingsRow(
                        icon = MaigoIcons.Code,
                        label = "Source",
                        trailing = MaigoSettingsTrailing.External,
                        onClick = {}
                    )
                }
            }
        }
        val label = layoutOf("Version").layoutInput.style
        assertEquals(14.sp, label.fontSize)
        assertEquals(FontWeight.Medium, label.fontWeight)
        assertEquals(colors.text, label.color)
        assertEquals(12.sp, layoutOf("Build").layoutInput.style.fontSize)
        assertEquals(colors.textSecondary, layoutOf("Build").layoutInput.style.color)
        val value = layoutOf("0.4.0").layoutInput.style
        assertEquals(13.sp, value.fontSize)
        assertEquals(colors.textSecondary, value.color)
        composeRule.onNodeWithText("Version").performClick()
        assertEquals(1, clicks)
        val rows = composeRule.onAllNodesWithTag(SETTINGS_ROW_TAG)
        assertTrue(rows[1].fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick) == null)
        // 12dp above and below a 20dp line, or the 2 lines of text: never less than 44dp.
        rows[1].assertHeightIsEqualTo(44.dp)
        rows[2].assertHeightIsEqualTo(44.dp)
        val trailing = composeRule.onAllNodesWithTag(SETTINGS_TRAILING_TAG, useUnmergedTree = true)
        trailing.assertCountEquals(2)
        trailing[0].assertWidthIsEqualTo(18.dp).assertHeightIsEqualTo(18.dp)
        trailing[1].assertWidthIsEqualTo(18.dp).assertHeightIsEqualTo(18.dp)
    }

    @Test
    fun `a destructive row writes in error and is announced as destructive`() {
        var clicks = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoSettingsRow(
                    icon = MaigoIcons.Trash,
                    label = "Reset maigo",
                    destructiveDescription = "Destructive action",
                    onClick = { clicks++ }
                )
            }
        }
        assertEquals(colors.error, layoutOf("Reset maigo").layoutInput.style.color)
        val config = composeRule.onNodeWithTag(SETTINGS_ROW_TAG).fetchSemanticsNode().config
        assertEquals("Destructive action", config.getOrNull(SemanticsProperties.StateDescription))
        assertEquals(Role.Button, config.getOrNull(SemanticsProperties.Role))
        composeRule.onNodeWithTag(SETTINGS_ROW_TAG).performClick()
        assertEquals(1, clicks)
    }

    private fun highlightedRow(animations: Boolean) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MaigoTheme {
                CompositionLocalProvider(LocalAnimationsEnabled provides animations) {
                    Box(Modifier.background(colors.surface).testTag("hl")) {
                        MaigoSettingsRow(icon = MaigoIcons.Info, label = "Version", highlighted = true)
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
    }

    @Test
    fun `the highlight is rowHighlight then goes out after about a second, fading`() {
        highlightedRow(animations = true)
        assertEquals(colors.rowHighlight, pixelAt("hl", 2, 2))
        composeRule.mainClock.advanceTimeBy(900)
        assertEquals(colors.rowHighlight, pixelAt("hl", 2, 2))
        composeRule.mainClock.advanceTimeBy(1_000 - 900 + 160)
        composeRule.mainClock.advanceTimeByFrame()
        val middle = pixelAt("hl", 2, 2)
        assertNotEquals(colors.rowHighlight, middle)
        assertNotEquals(colors.surface, middle)
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.mainClock.advanceTimeByFrame()
        assertEquals(colors.surface, pixelAt("hl", 2, 2))
    }

    @Test
    fun `the highlight goes out without fading when animations are off`() {
        highlightedRow(animations = false)
        assertEquals(colors.rowHighlight, pixelAt("hl", 2, 2))
        composeRule.mainClock.advanceTimeBy(1_000 + 32)
        composeRule.mainClock.advanceTimeByFrame()
        assertEquals(colors.surface, pixelAt("hl", 2, 2))
    }

    private fun touchRow(clicks: MutableList<Int>) {
        composeRule.setContent {
            MaigoTheme {
                Box(Modifier.padding(10.dp)) {
                    MaigoJumpRow(
                        items = persistentListOf(
                            MaigoJumpItem(MaigoIcons.Server, "Server", true) { clicks += 0 },
                            MaigoJumpItem(MaigoIcons.HardDrive, "Storage", false) { clicks += 1 },
                            MaigoJumpItem(MaigoIcons.Info, "About", false) { clicks += 2 }
                        ),
                        searchDescription = "Search settings",
                        onSearchClick = { clicks += 3 }
                    )
                }
            }
        }
    }

    private fun tap(xDp: Float, yDp: Float) {
        composeRule.onRoot().performTouchInput { click(Offset(xDp.dp.toPx(), yDp.dp.toPx())) }
    }

    @Test
    fun `a tap in the 2dp gap reaches exactly one button, the nearest`() {
        val clicks = mutableListOf<Int>()
        touchRow(clicks)
        // Track at 10dp; first button 13..53dp, second 55..95dp.
        tap(53.4f, 30f)
        assertEquals(listOf(0), clicks)
        tap(54.6f, 30f)
        assertEquals(listOf(0, 1), clicks)
    }

    @Test
    fun `a tap past the visual frame still reaches the button, inside and outside the track`() {
        val clicks = mutableListOf<Int>()
        touchRow(clicks)
        // Visual box of the first button: x 13..53, y 13..47. 3dp above it, inside the track (y 10..50).
        tap(33f, 10f)
        // 2.5dp to its left, inside the track padding.
        tap(10.5f, 30f)
        assertEquals(listOf(0, 0), clicks)
        // 2dp above the track itself: only the 48dp touch target can catch it.
        tap(33f, 8f)
        assertEquals(listOf(0, 0, 0), clicks)
    }

    @Test
    fun `a highlighted row lights again when its highlight key changes`() {
        composeRule.mainClock.autoAdvance = false
        var key by mutableIntStateOf(0)
        composeRule.setContent {
            MaigoTheme {
                Box(Modifier.background(colors.surface).testTag("hl")) {
                    MaigoSettingsRow(
                        icon = MaigoIcons.Info,
                        label = "Version",
                        highlighted = true,
                        highlightKey = key
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(600)
        key = 1
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(700)
        assertEquals(colors.rowHighlight, pixelAt("hl", 2, 2))
        composeRule.mainClock.advanceTimeBy(1_500)
        composeRule.mainClock.advanceTimeByFrame()
        assertEquals(colors.surface, pixelAt("hl", 2, 2))
    }

    @Test
    fun `the brand slot clips a mark that forces a larger size`() {
        composeRule.setContent {
            MaigoTheme {
                MaigoAccountHeader(name = "Mira Vale", line = "Navidrome") {
                    Box(Modifier.requiredSize(72.dp).background(Color.Red))
                }
            }
        }
        composeRule.onNodeWithTag(ACCOUNT_MARK_TAG, useUnmergedTree = true).assertWidthIsEqualTo(32.dp)
        assertEquals(Color.Red, pixelAt(ACCOUNT_AVATAR_TAG, 28, 28))
        assertEquals(colors.surfaceHigh, pixelAt(ACCOUNT_AVATAR_TAG, 6, 28))
    }

    @Test
    fun `highlight ranges stay valid on odd text`() {
        listOf(
            "İstanbul" to "istanbul",
            "ﬁne" to "fi",
            "go 😀 now" to "😀",
            "한국어 설정" to "설정",
            "e\u0301cole" to "ecole",
            "ΟΔΟΣ" to "οδος",
            "a\u0301" to "\u0301",
            "x\u0301" to "\u0301x",
            "tab\tNBSP\u00A0end" to "tab\tnbsp\u00A0END"
        ).forEach { (text, query) ->
            highlightRanges(text, query).forEach {
                assertTrue("$text $query $it", it.first >= 0 && it.first <= it.last && it.last < text.length)
            }
        }
        assertEquals(listOf(0..0), highlightRanges("İstanbul", "i").take(1))
        assertEquals(listOf(0..7), highlightRanges("İstanbul", "istanbul"))
        assertEquals(listOf(0..0), highlightRanges("ﬁne", "fi"))
        assertEquals(listOf(3..4), highlightRanges("go 😀 now", "😀"))
        assertEquals(listOf(4..5), highlightRanges("한국어 설정", "설정"))
        assertEquals(listOf(0..1, 5..5), highlightRanges("e\u0301cole", "e"))
        assertEquals(listOf(0..3), highlightRanges("ΟΔΟΣ", "οδος"))
        assertEquals(emptyList<IntRange>(), highlightRanges("a\u0301", "\u0301"))
        assertEquals(listOf(0..2, 4..7), highlightRanges("tab\tnbsp\u00A0end", "tab nbsp"))
    }

    @Test
    fun `account header has a 56dp surfaceHigh circle, a Sora 19sp bold name and a 12sp line`() {
        composeRule.setContent {
            MaigoTheme { MaigoAccountHeader(name = "Mira Vale", line = "Navidrome 0.54") {} }
        }
        val avatar = composeRule.onNodeWithTag(ACCOUNT_AVATAR_TAG)
        avatar.assertWidthIsEqualTo(56.dp).assertHeightIsEqualTo(56.dp)
        assertEquals(colors.surfaceHigh, pixelAt(ACCOUNT_AVATAR_TAG, 28, 28))
        assertNotEquals(colors.surfaceHigh, pixelAt(ACCOUNT_AVATAR_TAG, 0, 0))
        val name = layoutOf("Mira Vale").layoutInput.style
        assertEquals(19.sp, name.fontSize)
        assertEquals(FontWeight.Bold, name.fontWeight)
        assertEquals(MaigoTypography().soraFamily, name.fontFamily)
        assertEquals(colors.text, name.color)
        val lineStyle = layoutOf("Navidrome 0.54").layoutInput.style
        assertEquals(12.sp, lineStyle.fontSize)
        assertEquals(colors.textSecondary, lineStyle.color)
        val nameLeft = composeRule.onNodeWithText("Mira Vale").getBoundsInRoot().left
        assertEquals(14.dp, nameLeft - avatar.getBoundsInRoot().right)
    }

    @Test
    fun `the brand slot never exceeds 32dp, whatever the mark asks`() {
        composeRule.setContent {
            MaigoTheme {
                MaigoAccountHeader(name = "Mira Vale", line = "Navidrome") {
                    Box(Modifier.size(72.dp).testTag("mark"))
                }
            }
        }
        composeRule.onNodeWithTag("mark").assertWidthIsEqualTo(32.dp).assertHeightIsEqualTo(32.dp)
        val mark = composeRule.onNodeWithTag("mark").getBoundsInRoot()
        val avatar = composeRule.onNodeWithTag(ACCOUNT_AVATAR_TAG).getBoundsInRoot()
        assertEquals(avatar.left + 12.dp, mark.left)
        assertEquals(avatar.top + 12.dp, mark.top)
    }

    @Test
    fun `the brand slot shows a generic server icon when none is given`() {
        composeRule.setContent { MaigoTheme { MaigoAccountHeader(name = "Mira Vale", line = "Server") } }
        composeRule.onNodeWithTag("account-mark").assertWidthIsEqualTo(32.dp).assertHeightIsEqualTo(32.dp)
    }

    @Test
    fun `highlight ranges ignore case and accents and cover each word`() {
        assertEquals(listOf(0..3), highlightRanges("Élève", "ELEV"))
        assertEquals(listOf(2..4), highlightRanges("a eve", "éve"))
        assertEquals(listOf(0..2, 10..12), highlightRanges("Cache and cache", "cac"))
        assertEquals(listOf(0..1, 6..8), highlightRanges("Cache des sons", "ca des"))
        assertEquals(emptyList<IntRange>(), highlightRanges("Cache", ""))
        assertEquals(emptyList<IntRange>(), highlightRanges("Cache", "zzz"))
    }

    @Test
    fun `the found part is painted primary and the rest keeps the text color`() {
        composeRule.setContent {
            MaigoTheme {
                Box(Modifier.fillMaxSize()) {
                    MaigoHighlightedText(
                        text = "Clear the cache",
                        query = "cache",
                        style = MaigoTheme.typography.listTitle,
                        color = colors.text
                    )
                }
            }
        }
        val layout = layoutOf("Clear the cache")
        val spans = layout.layoutInput.text.spanStyles
        assertEquals(1, spans.size)
        assertEquals(10, spans.single().start)
        assertEquals(15, spans.single().end)
        assertEquals(colors.primary, spans.single().item.color)
        assertEquals(colors.text, layout.layoutInput.style.color)
    }

    @Test
    fun `a strong value is bold and in the text color`() {
        composeRule.setContent {
            MaigoTheme {
                MaigoSettingsCard {
                    MaigoSettingsRow(icon = MaigoIcons.HardDrive, label = "Total", value = "226 MB", valueStrong = true)
                    MaigoSettingsRow(icon = MaigoIcons.Image, label = "Covers", value = "184 MB")
                }
            }
        }
        val strong = layoutOf("226 MB").layoutInput.style
        assertEquals(13.sp, strong.fontSize)
        assertEquals(FontWeight.Bold, strong.fontWeight)
        assertEquals(colors.text, strong.color)
        val plain = layoutOf("184 MB").layoutInput.style
        assertEquals(colors.textSecondary, plain.color)
        assertNotEquals(FontWeight.Bold, plain.fontWeight)
    }
}
