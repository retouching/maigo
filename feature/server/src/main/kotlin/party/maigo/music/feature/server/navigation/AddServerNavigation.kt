package party.maigo.music.feature.server.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import party.maigo.music.feature.server.AddServerRoute

fun NavGraphBuilder.addServerScreen(onServerSaved: () -> Unit) {
    composable<AddServerDestination> { entry ->
        AddServerRoute(start = entry.toRoute<AddServerDestination>(), onServerSaved = onServerSaved)
    }
}
