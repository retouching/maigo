package party.maigo.music.feature.settings.navigation

import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import party.maigo.music.feature.settings.SettingsRoute
import party.maigo.music.feature.settings.licenses.LicenseTextRoute
import party.maigo.music.feature.settings.licenses.LicensesRoute
import party.maigo.music.feature.settings.search.SettingsSearchRoute

/**
 * The settings page, its search and the open source licenses. They move between each other through
 * [navController] in the graph they are declared in; [onBack] leaves the settings page. Signing out is not a callback:
 * [party.maigo.music.core.data.session.SessionEvents] tells the app's navigation, which clears the whole stack.
 *
 * A search result opens the settings page with that `focus` (the page scrolls to the row and lights it), in place of
 * the search and of the settings page under it.
 */
fun NavGraphBuilder.settingsScreens(navController: NavController, onBack: () -> Unit) {
    composable<SettingsDestination> {
        SettingsRoute(
            onBack = onBack,
            onOpenSearch = { navController.navigate(SettingsSearchDestination) { launchSingleTop = true } },
            onOpenLicenses = { navController.navigate(LicensesDestination) { launchSingleTop = true } }
        )
    }
    composable<SettingsSearchDestination> {
        SettingsSearchRoute(
            onBack = { navController.popBackStack() },
            onOpenSetting = { id -> navController.openSetting(id) }
        )
    }
    composable<LicensesDestination> {
        LicensesRoute(
            onBack = { navController.popBackStack() },
            onOpen = { id -> navController.navigate(LicenseDestination(id)) }
        )
    }
    composable<LicenseDestination> {
        LicenseTextRoute(onBack = { navController.popBackStack() })
    }
}

/**
 * Opens the settings page with [id] as its focus, in place of the search and of the settings page under it, if any.
 * The focus is an argument of the new page: a value set on the saved state of the page under the search never
 * reached its view model (that one has a saved state of its own).
 */
internal fun NavController.openSetting(id: String) {
    val pageUnder = previousBackStackEntry?.destination?.hasRoute<SettingsDestination>() == true
    navigate(SettingsDestination(focus = id)) {
        if (pageUnder) {
            popUpTo<SettingsDestination> { inclusive = true }
        } else {
            popUpTo<SettingsSearchDestination> { inclusive = true }
        }
    }
}
