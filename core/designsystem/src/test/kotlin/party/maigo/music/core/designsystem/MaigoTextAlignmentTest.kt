package party.maigo.music.core.designsystem

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import party.maigo.music.core.designsystem.component.MaigoAlbumCard
import party.maigo.music.core.designsystem.component.fixedLineHeight
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.designsystem.theme.MaigoTypography

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xxhdpi")
class MaigoTextAlignmentTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun everyTextStyleCentersItsGlyphsInAFixedLineWithoutFontPadding() {
        val typography = MaigoTypography()
        val styles = MaigoTypography::class.java.declaredFields
            .filter { it.type == TextStyle::class.java }
            .map { field ->
                field.isAccessible = true
                field.name to field.get(typography) as TextStyle
            }
        assertTrue(styles.size >= 19)
        styles.forEach { (name, style) ->
            assertNotEquals("$name lineHeight", TextUnit.Unspecified, style.lineHeight)
            assertEquals("$name alignment", LineHeightStyle.Alignment.Center, style.lineHeightStyle?.alignment)
            assertEquals("$name trim", LineHeightStyle.Trim.None, style.lineHeightStyle?.trim)
            @Suppress("DEPRECATION")
            assertEquals("$name font padding", false, style.platformStyle?.paragraphStyle?.includeFontPadding)
        }
    }

    @Test
    fun latinAndJapaneseCardTextsAreCenteredOnTheSameLines() {
        rule.setContent {
            MaigoTheme {
                Row {
                    MaigoAlbumCard(title = "Hello", subtitle = "Artist", cover = { Spacer(Modifier) })
                    MaigoAlbumCard(title = "こんにちは", subtitle = "アーティスト", cover = { Spacer(Modifier) })
                }
            }
        }
        listOf("Hello" to "こんにちは", "Artist" to "アーティスト").forEach { (latin, japanese) ->
            val a = rule.onNodeWithText(latin).getUnclippedBoundsInRoot()
            val b = rule.onNodeWithText(japanese).getUnclippedBoundsInRoot()
            // A fallback font grows its line past lineHeight: the line is centered in a fixed box, so the
            // line centers (and the lines under them) stay level across cards.
            assertEquals("$latin center", (a.top + a.bottom).value / 2, (b.top + b.bottom).value / 2, 0.5f)
        }
    }

    @Test
    fun fixedLineHeightFollowsTheFontScaleAndIgnoresAStyleWithoutLineHeight() {
        rule.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, 2f)
            ) {
                MaigoTheme {
                    Row {
                        MaigoAlbumCard(title = "Scaled", subtitle = "x", cover = { Spacer(Modifier) })
                        androidx.compose.material3.Text(
                            "Plain",
                            style = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                            modifier = Modifier.fixedLineHeight(androidx.compose.ui.text.TextStyle(fontSize = 13.sp))
                        )
                    }
                }
            }
        }
        // cardTitle: 18sp line height. At font scale 2 the box is the platform's scaled value (30dp, nonlinear
        // scaling), far above the 18dp of scale 1, so the subtitle starts that far under the title.
        val title = rule.onNodeWithText("Scaled").getUnclippedBoundsInRoot()
        val subtitle = rule.onNodeWithText("x").getUnclippedBoundsInRoot()
        assertTrue(subtitle.top.value - title.top.value > 24f)
        // No lineHeight: the text keeps its natural height (more than 13dp at scale 2, not a fixed box).
        assertTrue(rule.onNodeWithText("Plain").getUnclippedBoundsInRoot().height.value > 20f)
    }
}
