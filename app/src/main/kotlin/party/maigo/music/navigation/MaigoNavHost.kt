package party.maigo.music.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import party.maigo.music.feature.home.navigation.HomeDestination
import party.maigo.music.feature.home.navigation.homeScreen
import party.maigo.music.feature.server.navigation.AddServerDestination
import party.maigo.music.feature.server.navigation.addServerScreen

/**
 * Root navigation. The start destination is fixed when the host is first shown ([startAtHome] is read once):
 * when the server list changes later, navigation moves explicitly, and only here. After a server is saved, the
 * add-server screen leaves the back stack, so Back on the home closes the app. When the server rejects the
 * credentials and is forgotten, the home sends one event: the add-server screen opens with the address and the
 * username, the home leaves the back stack (Back closes the app). The startup state going back to `NeedsServer` at
 * the same time changes no destination: [startAtHome] is not read again.
 */
@Composable
fun MaigoNavHost(startAtHome: Boolean, modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val startAtHomeOnce = rememberSaveable { startAtHome }
    NavHost(
        navController = navController,
        startDestination = if (startAtHomeOnce) HomeDestination else AddServerDestination(),
        modifier = modifier
    ) {
        addServerScreen(
            onServerSaved = {
                navController.navigate(HomeDestination) {
                    popUpTo<AddServerDestination> { inclusive = true }
                }
            }
        )
        homeScreen(
            onSignedOut = { address, username ->
                navController.navigate(
                    AddServerDestination(address = address, username = username, credentialsRejected = true)
                ) {
                    popUpTo<HomeDestination> { inclusive = true }
                }
            }
        )
    }
}
