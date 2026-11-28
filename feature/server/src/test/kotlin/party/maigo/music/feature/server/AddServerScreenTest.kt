package party.maigo.music.feature.server

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.DomainError

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class AddServerScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val address = TextFieldState()
    private val username = TextFieldState()
    private val password = TextFieldState()
    private val name = TextFieldState()
    private val actions = mutableListOf<AddServerAction>()

    private fun show(state: AddServerUiState) {
        composeRule.setContent {
            MaigoTheme {
                AddServerScreen(
                    state = state,
                    addressState = address,
                    usernameState = username,
                    passwordState = password,
                    nameState = name,
                    onAction = { actions += it }
                )
            }
        }
    }

    private fun field(tag: String): SemanticsNodeInteraction = composeRule.onNode(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText) and hasAnyAncestor(hasTestTag(tag))
    )

    @Test
    fun `empty form shows the brand copy and a disabled connect button`() {
        show(AddServerUiState())
        composeRule.onNodeWithText("Add a server").assertExists()
        composeRule.onNodeWithText("Subsonic").assertExists()
        composeRule.onNodeWithText("Works with Navidrome, Gonic and Airsonic").assertExists()
        composeRule.onNodeWithTag(AddServerTags.CONNECT).assertIsNotEnabled()
    }

    @Test
    fun `empty rows show the placeholders and the address has focus`() {
        show(AddServerUiState())
        composeRule.onNodeWithText("https://music.example.org").assertExists()
        // Label and placeholder share the same text.
        composeRule.onAllNodesWithText("Username", useUnmergedTree = true).assertCountEquals(2)
        composeRule.onAllNodesWithText("Password", useUnmergedTree = true).assertCountEquals(2)
        field(AddServerTags.ADDRESS).assertIsFocused()
    }

    @Test
    fun `naming step focuses the name`() {
        show(AddServerUiState(step = AddServerStep.Naming))
        field(AddServerTags.NAME).assertIsFocused()
    }

    @Test
    fun `typing reaches the field states and connect sends the action`() {
        show(AddServerUiState(canSubmit = true))
        field(AddServerTags.ADDRESS).performTextInput("https://music.example.org")
        field(AddServerTags.USERNAME).performTextInput("minami")
        assertEquals("https://music.example.org", address.text.toString())
        assertEquals("minami", username.text.toString())
        composeRule.onNodeWithTag(AddServerTags.CONNECT).assertIsEnabled().performClick()
        assertEquals(listOf<AddServerAction>(AddServerAction.Connect), actions)
    }

    @Test
    fun `connect clears the focus so the keyboard closes before the dialog`() {
        show(AddServerUiState(canSubmit = true))
        field(AddServerTags.ADDRESS).assertIsFocused()
        composeRule.onNodeWithTag(AddServerTags.CONNECT).performClick()
        field(AddServerTags.ADDRESS).assertIsNotFocused()
        assertEquals(listOf<AddServerAction>(AddServerAction.Connect), actions)
    }

    @Test
    fun `save clears the focus`() {
        show(AddServerUiState(step = AddServerStep.Naming, canSubmit = true))
        field(AddServerTags.NAME).assertIsFocused()
        composeRule.onNodeWithTag(AddServerTags.SAVE).performClick()
        field(AddServerTags.NAME).assertIsNotFocused()
        assertEquals(listOf<AddServerAction>(AddServerAction.Save), actions)
    }

    @Test
    fun `busy locks the fields and shows the busy label`() {
        show(AddServerUiState(isBusy = true, canSubmit = true))
        composeRule.onNodeWithText("Connecting").assertExists()
        field(AddServerTags.ADDRESS).assertIsNotEnabled()
        field(AddServerTags.PASSWORD).assertIsNotEnabled()
    }

    @Test
    fun `credential error shows one message under the card and no alert`() {
        show(AddServerUiState(error = DomainError.Unauthorized))
        composeRule.onNodeWithText("Incorrect username or password.").assertExists()
        composeRule.onNodeWithTag(AddServerTags.ALERT).assertDoesNotExist()
    }

    @Test
    fun `network error shows the alert`() {
        show(AddServerUiState(error = DomainError.NetworkUnavailable))
        composeRule.onNodeWithTag(AddServerTags.ALERT).assertExists()
        composeRule.onNodeWithText("No network connection.").assertExists()
        composeRule.onNodeWithTag(AddServerTags.FIELD_ERROR).assertDoesNotExist()
    }

    @Test
    fun `invalid url error shows under the card`() {
        show(AddServerUiState(error = DomainError.InvalidUrl))
        composeRule.onNodeWithTag(AddServerTags.FIELD_ERROR).assertExists()
        composeRule.onNodeWithTag(AddServerTags.ALERT).assertDoesNotExist()
    }

    @Test
    fun `cleartext dialog sends confirm and cancel`() {
        show(AddServerUiState(showCleartextDialog = true))
        composeRule.onNodeWithText("Unencrypted connection").assertExists()
        composeRule.onNodeWithText("Continue with HTTP").performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals(listOf(AddServerAction.ConfirmCleartext, AddServerAction.DismissCleartext), actions)
    }

    @Test
    fun `naming step shows the connected server and a save button`() {
        name.replaceAll("Navidrome")
        show(AddServerUiState(step = AddServerStep.Naming, canSubmit = true, connectedServer = "Navidrome 0.58.0"))
        composeRule.onNodeWithText("Name this server").assertExists()
        composeRule.onNodeWithText("Connected to Navidrome 0.58.0").assertExists()
        composeRule.onNodeWithTag(AddServerTags.SAVE).assertIsEnabled().performClick()
        assertEquals(listOf<AddServerAction>(AddServerAction.Save), actions)
    }

    @Test
    fun `naming step with an empty name disables save`() {
        show(AddServerUiState(step = AddServerStep.Naming, canSubmit = false))
        composeRule.onNodeWithTag(AddServerTags.SAVE).assertIsNotEnabled()
    }

    @Test
    fun `naming step storage error shows the alert`() {
        show(AddServerUiState(step = AddServerStep.Naming, canSubmit = true, error = DomainError.StorageError))
        composeRule.onNodeWithTag(AddServerTags.ALERT).assertExists()
    }

    @Test
    fun `username and password carry autofill types, address does not`() {
        show(AddServerUiState())
        fun type(tag: String) = field(tag).fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentType)
        assertEquals(ContentType.Username, type(AddServerTags.USERNAME))
        assertEquals(ContentType.Password, type(AddServerTags.PASSWORD))
        assertNull(type(AddServerTags.ADDRESS))
    }

    private fun TextFieldState.replaceAll(text: String) {
        edit { replace(0, length, text) }
    }
}
