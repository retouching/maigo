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
 * A search result goes back to the page under it and sets its `focus` (the page scrolls to the row and lights it);
 * without a settings page under the search, it opens one with that focus in place of the search.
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

/** Goes back to the settings page under the search with [id] as its focus, or opens one in place of the search. */
internal fun NavController.openSetting(id: String) {
    val page = previousBackStackEntry?.takeIf { it.destination.hasRoute<SettingsDestination>() }
    if (page != null) {
        page.savedStateHandle[SettingsDestination.FOCUS] = id
        popBackStack()
    } else {
        navigate(SettingsDestination(focus = id)) {
            popUpTo<SettingsSearchDestination> { inclusive = true }
        }
    }
}
