package party.maigo.music.feature.server.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import party.maigo.music.feature.server.AddServerRoute

fun NavGraphBuilder.addServerScreen(onServerSaved: () -> Unit) {
    composable<AddServerDestination> {
        AddServerRoute(onServerSaved = onServerSaved)
    }
}
