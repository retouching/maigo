package party.maigo.music.feature.settings.search

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import party.maigo.music.core.designsystem.theme.MaigoColors
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.feature.settings.SettingIds

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h2000dp")
class SettingsSearchScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val actions = mutableListOf<SettingsSearchAction>()
    private val opened = mutableListOf<String>()
    private val current = mutableStateOf(SettingsSearchUiState())
    private val field = TextFieldState()

    /** The screen fed by its own matching, like the view model does. */
    private val hidden = mutableListOf<String>()
    private val keyboard = object : SoftwareKeyboardController {
        override fun show() = Unit

        override fun hide() {
            hidden += "hide"
        }
    }

    private fun show() {
        composeRule.setContent {
            MaigoTheme {
                CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                    SettingsSearchScreen(
                        state = current.value,
                        onAction = { action ->
                            actions += action
                            update()
                        },
                        onBack = { opened += "back" },
                        onOpenSetting = { opened += it },
                        fieldState = field
                    )
                }
            }
        }
    }

    private fun update() {
        val settings = actions.filterIsInstance<SettingsSearchAction.SettingsChanged>().lastOrNull()?.settings
            ?: return
        val query = actions.filterIsInstance<SettingsSearchAction.QueryChanged>().lastOrNull()?.text.orEmpty().trim()
        current.value = SettingsSearchUiState(query, searchSettings(settings, query).toImmutableList())
    }

    @Test
    fun `9_4b the field opens focused, with nothing else`() {
        show()
        composeRule.onNode(hasSetTextAction()).assertIsFocused()
        composeRule.onNodeWithText("Search settings").assertIsDisplayed()
        composeRule.onNodeWithTag(SettingsSearchTags.EMPTY).assertDoesNotExist()
        composeRule.onNodeWithTag(SettingsSearchTags.result(SettingIds.VERSION)).assertDoesNotExist()
        val sent = actions.filterIsInstance<SettingsSearchAction.SettingsChanged>().last().settings
        assertEquals(12, sent.size)
        assertEquals("Version", sent.first { it.id == SettingIds.VERSION }.label)
        assertEquals("About", sent.first { it.id == SettingIds.VERSION }.section)
    }

    @Test
    fun `9_4 results show the label with the found part in primary and the section under it`() {
        show()
        composeRule.onNode(hasSetTextAction()).performTextInput("ver")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(SettingsSearchTags.result(SettingIds.TYPE_VERSION)).assertIsDisplayed()
        composeRule.onNodeWithTag(SettingsSearchTags.result(SettingIds.VERSION)).assertIsDisplayed()
        composeRule.onNodeWithText("Server", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("About", useUnmergedTree = true).assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText("Type and version", useUnmergedTree = true).fetchSemanticsNode()
            .config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        val span = layouts.single().layoutInput.text.spanStyles.single()
        assertEquals(9, span.start)
        assertEquals(12, span.end)
        assertEquals(MaigoColors().primary, span.item.color)
        hidden.clear()
        composeRule.onNodeWithTag(SettingsSearchTags.result(SettingIds.VERSION)).performClick()
        assertEquals(listOf(SettingIds.VERSION), opened)
        assertEquals(listOf("hide"), hidden)
    }

    @Test
    fun `9_5 a query that finds nothing shows the title alone`() {
        show()
        composeRule.onNode(hasSetTextAction()).performTextInput("theme")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(SettingsSearchTags.EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText("No setting found", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `the back arrow leaves`() {
        show()
        composeRule.onNode(hasContentDescription("Back")).performClick()
        assertTrue("back" in opened)
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `accented French labels are found without the accents`() {
        show()
        composeRule.onNode(hasSetTextAction()).performTextInput("donnees")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(SettingsSearchTags.result(SettingIds.DATA)).assertIsDisplayed()
        composeRule.onNodeWithText("Stockage", useUnmergedTree = true).assertIsDisplayed()
    }
}
