package party.maigo.music.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.data.session.SessionEvent
import party.maigo.music.feature.home.navigation.HomeDestination
import party.maigo.music.feature.home.navigation.homeScreen
import party.maigo.music.feature.server.navigation.AddServerDestination
import party.maigo.music.feature.server.navigation.addServerScreen

/**
 * Root navigation. The start destination is fixed when the host is first shown ([startAtHome] is read once):
 * when the server list changes later, navigation moves explicitly, and only here. After a server is saved, the
 * add-server screen leaves the back stack, so Back on the home closes the app. When a server is forgotten, the shared
 * session sends one event: rejected credentials open the add-server form with the address, the username and the
 * credentials error, a sign-out opens it empty, and the whole back stack goes (Back closes the app). The startup state
 * going back to `NeedsServer` at the same time changes no destination: [startAtHome] is not read again.
 */
@Composable
fun MaigoNavHost(startAtHome: Boolean, modifier: Modifier = Modifier, session: SessionViewModel = hiltViewModel()) {
    MaigoNavHostContent(startAtHome = startAtHome, sessionEvents = session.events, modifier = modifier)
}

/** The host itself; tests give their own [sessionEvents] and stand-in screens through [graph]. */
@Composable
internal fun MaigoNavHostContent(
    startAtHome: Boolean,
    sessionEvents: Flow<SessionEvent>,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    graph: NavGraphBuilder.() -> Unit = { maigoGraph(navController) }
) {
    val startAtHomeOnce = rememberSaveable { startAtHome }
    LaunchedEffect(navController, sessionEvents) {
        sessionEvents.collect { event -> navController.openAddServer(event) }
    }
    NavHost(
        navController = navController,
        startDestination = if (startAtHomeOnce) HomeDestination else AddServerDestination(),
        modifier = modifier,
        builder = graph
    )
}

private fun NavGraphBuilder.maigoGraph(navController: NavController) {
    addServerScreen(
        onServerSaved = {
            navController.navigate(HomeDestination) {
                popUpTo<AddServerDestination> { inclusive = true }
            }
        }
    )
    homeScreen(
        onOpenSettings = {},
        onOpenFavorites = {},
        onOpenAlbum = {},
        onOpenArtist = {},
        onOpenPlaylist = {},
        onOpenLibrary = { _, _ -> }
    )
}

/** The server is gone: the add-server form, alone on the back stack. */
private fun NavController.openAddServer(event: SessionEvent) {
    val destination = when (event) {
        is SessionEvent.CredentialsRejected ->
            AddServerDestination(address = event.address, username = event.username, credentialsRejected = true)
        SessionEvent.SignedOut -> AddServerDestination()
    }
    navigate(destination) {
        popUpTo(graph.id) { inclusive = true }
    }
}
