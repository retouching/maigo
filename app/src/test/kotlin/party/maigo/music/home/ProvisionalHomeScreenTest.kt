package party.maigo.music.home

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import party.maigo.music.core.designsystem.theme.MaigoTheme

@RunWith(RobolectricTestRunner::class)
class ProvisionalHomeScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `shows the server name and its details`() {
        composeRule.setContent {
            MaigoTheme {
                ProvisionalHomeScreen(
                    ProvisionalHomeUiState("Navidrome", "music.example.org", "minami", "Navidrome 0.58.0")
                )
            }
        }
        composeRule.onNodeWithTag(ProvisionalHomeTags.TITLE).assertExists()
        composeRule.onNodeWithText("Navidrome").assertExists()
        composeRule.onNodeWithText("Address", substring = true).assertExists()
        composeRule.onNodeWithText("music.example.org", substring = true).assertExists()
        composeRule.onNodeWithText("minami", substring = true).assertExists()
        composeRule.onNodeWithText("Navidrome 0.58.0", substring = true).assertExists()
    }

    @Test
    @Config(qualifiers = "fr")
    fun `missing values are hidden`() {
        composeRule.setContent { MaigoTheme { ProvisionalHomeScreen(ProvisionalHomeUiState("Maison")) } }
        composeRule.onNodeWithText("Maison").assertExists()
        composeRule.onNodeWithTag(ProvisionalHomeTags.DETAILS).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "fr")
    fun `french labels`() {
        composeRule.setContent {
            MaigoTheme { ProvisionalHomeScreen(ProvisionalHomeUiState("Maison", "a.b", "minami", "Gonic")) }
        }
        composeRule.onNodeWithText("Adresse", substring = true).assertExists()
        composeRule.onNodeWithText("Identifiant", substring = true).assertExists()
    }
}
