package party.maigo.music.core.designsystem

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import party.maigo.music.core.designsystem.component.MaigoFieldGroup
import party.maigo.music.core.designsystem.component.MaigoFieldRow
import party.maigo.music.core.designsystem.component.MaigoPasswordVisibilityButton
import party.maigo.music.core.designsystem.theme.MaigoTheme

@RunWith(RobolectricTestRunner::class)
class MaigoFieldRowTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `label is shown and merged into the field`() {
        composeRule.setContent {
            MaigoTheme {
                MaigoFieldGroup {
                    MaigoFieldRow(label = "Address", state = TextFieldState("https://x.test"))
                }
            }
        }
        composeRule.onNodeWithText("Address").assertExists()
        composeRule.onNode(hasSetTextAction()).assertTextContains("Address")
    }

    @Test
    fun `error message is exposed on the field`() {
        composeRule.setContent {
            MaigoTheme {
                MaigoFieldGroup {
                    MaigoFieldRow(label = "Username", state = TextFieldState("a"), errorMessage = "Wrong login.")
                    MaigoFieldRow(label = "Password", state = TextFieldState("b"))
                }
            }
        }
        val fields = composeRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes()
        assertEquals("Wrong login.", fields[0].config.getOrNull(SemanticsProperties.Error))
        assertNull(fields[1].config.getOrNull(SemanticsProperties.Error))
    }

    @Test
    fun `locked row is disabled`() {
        composeRule.setContent {
            MaigoTheme {
                MaigoFieldGroup {
                    MaigoFieldRow(label = "Name", state = TextFieldState("x"), enabled = false)
                }
            }
        }
        composeRule.onNodeWithText("Name").assertIsNotEnabled()
    }

    @Test
    fun `typing reports the new value`() {
        val state = TextFieldState()
        composeRule.setContent {
            MaigoTheme {
                MaigoFieldGroup {
                    MaigoFieldRow(label = "Name", state = state)
                }
            }
        }
        composeRule.onNode(hasSetTextAction()).performTextInput("abc")
        assertEquals("abc", state.text.toString())
    }

    @Test
    fun `eye button toggles and exposes a localized description`() {
        var visible by mutableStateOf(false)
        composeRule.setContent {
            MaigoTheme {
                MaigoFieldGroup {
                    MaigoFieldRow(
                        label = "Password",
                        state = TextFieldState("x"),
                        trailing = {
                            MaigoPasswordVisibilityButton(visible = visible, onToggle = { visible = !visible })
                        }
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription("Show password").assertContentDescriptionEquals("Show password")
        composeRule.onNodeWithContentDescription("Show password").performClick()
        composeRule.onNodeWithContentDescription("Hide password").assertExists()
    }

    @Test
    fun `autofill content type is exposed on the field and absent by default`() {
        composeRule.setContent {
            MaigoTheme {
                MaigoFieldGroup {
                    MaigoFieldRow(label = "Username", state = TextFieldState("a"), autofill = ContentType.Username)
                    MaigoFieldRow(
                        label = "Password",
                        state = TextFieldState("b"),
                        isPassword = true,
                        autofill = ContentType.Password
                    )
                    MaigoFieldRow(label = "Address", state = TextFieldState("c"))
                }
            }
        }
        val fields = composeRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes()
        assertEquals(ContentType.Username, fields[0].config.getOrNull(SemanticsProperties.ContentType))
        assertEquals(ContentType.Password, fields[1].config.getOrNull(SemanticsProperties.ContentType))
        assertNull(fields[2].config.getOrNull(SemanticsProperties.ContentType))
    }
}
