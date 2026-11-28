package party.maigo.music.startup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.R
import party.maigo.music.core.designsystem.theme.MaigoTheme

@RunWith(RobolectricTestRunner::class)
class StartupFailureScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun text(id: Int) = RuntimeEnvironment.getApplication().getString(id)

    private var retries = 0
    private var resets = 0

    private fun show(state: StartupState.Failed) {
        composeRule.setContent {
            MaigoTheme { StartupFailureScreen(state = state, onRetry = { retries++ }, onReset = { resets++ }) }
        }
    }

    @Test
    fun `a first failure shows the explanation and only the retry`() {
        show(StartupState.Failed(StartupFailure.KeyLost, retriedOnce = false, busy = false))
        composeRule.onNodeWithText(text(R.string.startup_failed_title)).assertExists()
        composeRule.onNodeWithText(text(R.string.startup_key_lost_body)).assertExists()
        composeRule.onNodeWithTag(StartupTags.RESET).assertDoesNotExist()

        composeRule.onNodeWithText(text(R.string.startup_retry)).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun `a running retry shows the busy label and ignores clicks`() {
        show(StartupState.Failed(StartupFailure.KeyLost, retriedOnce = false, busy = true))
        composeRule.onNodeWithText(text(R.string.startup_retrying)).assertIsNotEnabled()
    }

    @Test
    fun `after a failed retry the reset is offered`() {
        show(StartupState.Failed(StartupFailure.KeyLost, retriedOnce = true, busy = false))
        composeRule.onNodeWithText(text(R.string.startup_key_lost_body_retried)).assertExists()
        composeRule.onNodeWithText(text(R.string.startup_reset)).assertExists()
    }

    @Test
    fun `the reset asks for confirmation before running`() {
        show(StartupState.Failed(StartupFailure.KeyLost, retriedOnce = true, busy = false))
        composeRule.onNodeWithText(text(R.string.startup_reset)).performClick()
        composeRule.onNodeWithTag(StartupTags.RESET_DIALOG).assertExists()
        assertEquals(0, resets)

        composeRule.onNodeWithText(text(R.string.startup_reset_confirm)).performClick()
        assertEquals(1, resets)
        composeRule.onNodeWithTag(StartupTags.RESET_DIALOG).assertDoesNotExist()
    }

    @Test
    fun `cancel closes the dialog without resetting`() {
        show(StartupState.Failed(StartupFailure.KeyLost, retriedOnce = true, busy = false))
        composeRule.onNodeWithText(text(R.string.startup_reset)).performClick()
        composeRule.onNodeWithText(text(R.string.startup_reset_cancel)).performClick()
        composeRule.onNodeWithTag(StartupTags.RESET_DIALOG).assertDoesNotExist()
        assertEquals(0, resets)
    }

    @Test
    fun `the reset button is disabled while busy`() {
        var state by mutableStateOf(StartupState.Failed(StartupFailure.KeyLost, retriedOnce = true, busy = true))
        composeRule.setContent { MaigoTheme { StartupFailureScreen(state = state, onRetry = {}, onReset = {}) } }
        composeRule.onNodeWithText(text(R.string.startup_reset)).assertIsNotEnabled()
        state = StartupState.Failed(StartupFailure.KeyLost, retriedOnce = true, busy = false)
        composeRule.onNodeWithText(text(R.string.startup_retry)).assertExists()
    }

    @Test
    fun `each cause shows its own text, short on the first failure`() {
        val bodies = mapOf(
            StartupFailure.KeyLost to R.string.startup_key_lost_body,
            StartupFailure.Corrupted to R.string.startup_corrupted_body,
            StartupFailure.Other to R.string.startup_other_body
        )
        var cause by mutableStateOf(StartupFailure.KeyLost)
        composeRule.setContent {
            MaigoTheme {
                StartupFailureScreen(StartupState.Failed(cause, retriedOnce = false, busy = false), {}, {})
            }
        }
        for ((failure, body) in bodies) {
            cause = failure
            composeRule.onNodeWithText(text(R.string.startup_failed_title)).assertExists()
            composeRule.onNodeWithText(text(body)).assertExists()
            composeRule.onNodeWithTag(StartupTags.RESET).assertDoesNotExist()
        }
    }

    @Test
    fun `a damaged database offers the reset after a failed retry`() {
        show(StartupState.Failed(StartupFailure.Corrupted, retriedOnce = true, busy = false))
        composeRule.onNodeWithText(text(R.string.startup_corrupted_body_retried)).assertExists()
        composeRule.onNodeWithTag(StartupTags.RESET).assertExists()
    }

    @Test
    fun `a full disk asks to free space and never offers the reset`() {
        show(StartupState.Failed(StartupFailure.Full, retriedOnce = true, busy = false))
        composeRule.onNodeWithText(text(R.string.startup_full_title)).assertExists()
        composeRule.onNodeWithText(text(R.string.startup_full_body)).assertExists()
        composeRule.onNodeWithTag(StartupTags.RESET).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.startup_retry)).assertExists()
    }
}
