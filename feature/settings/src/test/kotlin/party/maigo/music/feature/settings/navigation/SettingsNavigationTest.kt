package party.maigo.music.feature.settings.navigation

import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import party.maigo.music.feature.settings.SettingIds

/** The search to page round trip of [openSetting], on a real NavHost with stand-in screens (no Hilt). */
@RunWith(RobolectricTestRunner::class)
class SettingsNavigationTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var navController: NavHostController

    private fun host(start: Any) {
        composeRule.setContent {
            navController = rememberNavController()
            NavHost(navController, startDestination = start) {
                composable<SettingsDestination> { BasicText("page") }
                composable<SettingsSearchDestination> { BasicText("search") }
            }
        }
        composeRule.waitForIdle()
    }

    private fun searchStillThere() =
        navController.currentBackStack.value.any { it.destination.hasRoute<SettingsSearchDestination>() }

    @Test
    fun `a result goes back to the page under the search and sets its focus`() {
        host(SettingsDestination())
        composeRule.runOnIdle { navController.navigate(SettingsSearchDestination) }
        composeRule.runOnIdle { navController.openSetting(SettingIds.VERSION) }
        composeRule.waitForIdle()
        val page = navController.currentBackStackEntry
        assertTrue(page?.destination?.hasRoute<SettingsDestination>() == true)
        assertEquals(SettingIds.VERSION, page?.savedStateHandle?.get<String>(SettingsDestination.FOCUS))
        assertFalse(searchStillThere())
        // The page is the one that was there: no second settings page on the stack.
        assertEquals(
            1,
            navController.currentBackStack.value.count { it.destination.hasRoute<SettingsDestination>() }
        )
    }

    @Test
    fun `without a page under the search, a result opens one with the focus in place of the search`() {
        host(SettingsSearchDestination)
        composeRule.runOnIdle { navController.openSetting(SettingIds.CLEAR_CACHE) }
        composeRule.waitForIdle()
        val page = navController.currentBackStackEntry
        assertTrue(page?.destination?.hasRoute<SettingsDestination>() == true)
        assertEquals(SettingIds.CLEAR_CACHE, page?.toRoute<SettingsDestination>()?.focus)
        assertFalse(searchStillThere())
    }
}
