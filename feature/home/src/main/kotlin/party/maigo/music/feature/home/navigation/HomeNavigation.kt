package party.maigo.music.feature.home.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import party.maigo.music.feature.home.HomeRoute

fun NavGraphBuilder.homeScreen(onSignedOut: (address: String, username: String) -> Unit) {
    composable<HomeDestination> {
        HomeRoute(onSignedOut = onSignedOut)
    }
}
