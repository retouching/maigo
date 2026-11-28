package party.maigo.music.core.designsystem

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import party.maigo.music.core.designsystem.component.MaigoStartupLoader
import party.maigo.music.core.designsystem.theme.MaigoTheme

@RunWith(RobolectricTestRunner::class)
class MaigoStartupLoaderTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val bar = hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)

    @Test
    fun `bar is absent before 400 ms and present after`() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { MaigoTheme { MaigoStartupLoader() } }

        composeRule.mainClock.advanceTimeBy(399)
        composeRule.onNode(bar).assertDoesNotExist()

        composeRule.mainClock.advanceTimeBy(100)
        composeRule.onNode(bar).assertExists()
    }
}
