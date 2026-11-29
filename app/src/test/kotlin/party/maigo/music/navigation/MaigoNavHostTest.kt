package party.maigo.music.navigation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.navigation.NavGraph
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import party.maigo.music.core.data.session.SessionEvent
import party.maigo.music.core.designsystem.theme.MaigoTheme

@RunWith(RobolectricTestRunner::class)
class MaigoNavHostTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val events = Channel<SessionEvent>(Channel.UNLIMITED)
    private lateinit var navController: NavHostController

    /** The real shell with stand-in screens: the add-server one prints the arguments it received. */
    private fun show(startAtHome: Boolean) {
        composeRule.setContent {
            navController = rememberNavController()
            MaigoTheme {
                MaigoShell(
                    startAtHome = startAtHome,
                    sessionEvents = events.receiveAsFlow(),
                    navController = navController,
                    screens = remember { StandInScreens {} }
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun screen() = composeRule.onNodeWithTag(STAND_IN_SCREEN)

    /** The destinations on the back stack, the graph itself left out. */
    private fun screens() = navController.currentBackStack.value.map { it.destination }.filterNot { it is NavGraph }

    @Test
    fun `rejected credentials open the add-server form prefilled with the error, alone on the stack`() {
        show(startAtHome = true)
        screen().assertTextEquals("home")

        events.trySend(SessionEvent.CredentialsRejected("https://music.example.org", "alice"))
        composeRule.waitForIdle()

        screen().assertTextEquals("add-server:https://music.example.org|alice|true")
        assertEquals(1, screens().size)
    }

    @Test
    fun `a sign-out opens an empty add-server form, alone on the stack`() {
        show(startAtHome = true)

        events.trySend(SessionEvent.SignedOut)
        composeRule.waitForIdle()

        screen().assertTextEquals("add-server:null|null|false")
        assertEquals(1, screens().size)
    }

    @Test
    fun `a rejection on the add-server screen replaces it with the prefilled form`() {
        show(startAtHome = false)

        events.trySend(SessionEvent.CredentialsRejected("https://music.example.org", "alice"))
        composeRule.waitForIdle()

        screen().assertTextEquals("add-server:https://music.example.org|alice|true")
        assertEquals(1, screens().size)
    }
}
