package party.maigo.music.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import party.maigo.music.feature.server.navigation.AddServerDestination
import party.maigo.music.feature.server.navigation.addServerScreen
import party.maigo.music.home.HomeDestination
import party.maigo.music.home.ProvisionalHomeRoute

/**
 * Root navigation. The start destination is fixed when the host is first shown ([startAtHome] is read once):
 * when the server list changes later, navigation moves explicitly. After a server is saved, the add-server
 * screen leaves the back stack, so Back on the home closes the app.
 */
@Composable
fun MaigoNavHost(startAtHome: Boolean, modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val startAtHomeOnce = rememberSaveable { startAtHome }
    NavHost(
        navController = navController,
        startDestination = if (startAtHomeOnce) HomeDestination else AddServerDestination,
        modifier = modifier
    ) {
        addServerScreen(
            onServerSaved = {
                navController.navigate(HomeDestination) {
                    popUpTo(AddServerDestination) { inclusive = true }
                }
            }
        )
        composable<HomeDestination> { ProvisionalHomeRoute() }
    }
}
