package party.maigo.music.feature.settings.licenses

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import party.maigo.music.core.designsystem.theme.MaigoTheme

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h2000dp")
class LicensesScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val opened = mutableListOf<String>()

    @Test
    fun `the list shows the libraries, the fonts, the icons and the server logos`() {
        val activity =
            LibraryRowUi(LicenseIds.library("androidx.activity", "activity"), "Activity", "Apache License 2.0")
        composeRule.setContent {
            MaigoTheme {
                LicensesScreen(LicensesUiState(persistentListOf(activity)), onBack = {}, onOpen = { opened += it })
            }
        }
        composeRule.onNodeWithText("Open source licenses").assertIsDisplayed()
        composeRule.onNodeWithText("Libraries").assertIsDisplayed()
        composeRule.onNodeWithText("Activity").assertIsDisplayed()
        composeRule.onNodeWithText("Apache License 2.0").assertIsDisplayed()
        composeRule.onNodeWithText("Sora").assertIsDisplayed()
        composeRule.onNodeWithText("Outfit").assertIsDisplayed()
        composeRule.onNodeWithText("Lucide").assertIsDisplayed()
        composeRule.onNodeWithTag(LicensesTags.LIST).performScrollToNode(hasText("Gonic"))
        composeRule.onNodeWithText("Based on the Go gopher by Renee French, CC BY 4.0").assertIsDisplayed()
        composeRule.onNodeWithText("Navidrome").assertIsDisplayed()
        composeRule.onNodeWithText("Subsonic").assertIsDisplayed()
        composeRule.onNodeWithText("Activity").performClick()
        composeRule.onNodeWithText("Gonic").performClick()
        assertEquals(listOf(activity.id, LicenseIds.GONIC), opened)
    }

    @Test
    fun `a license text fills the screen under its title`() {
        composeRule.setContent {
            MaigoTheme {
                LicenseTextScreen(
                    LicenseTextUiState(
                        loading = false,
                        title = UiText.Plain("Activity"),
                        subtitle = UiText.Plain("androidx.activity:activity:9.9.9"),
                        body = persistentListOf(UiText.Plain("Apache License text"))
                    ),
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithText("Activity").assertIsDisplayed()
        composeRule.onNodeWithText("androidx.activity:activity:9.9.9").assertIsDisplayed()
        composeRule.onNodeWithText("Apache License text").assertIsDisplayed()
    }
}
