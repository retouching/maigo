package party.maigo.music.navigation

import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.toRoute
import party.maigo.music.core.data.session.SessionEvent
import party.maigo.music.core.model.library.Decade
import party.maigo.music.feature.home.navigation.HomeDestination
import party.maigo.music.feature.library.navigation.AlbumDestination
import party.maigo.music.feature.library.navigation.ArtistDestination
import party.maigo.music.feature.library.navigation.LibraryDestination
import party.maigo.music.feature.library.navigation.PlaylistDestination
import party.maigo.music.feature.server.navigation.AddServerDestination
import party.maigo.music.feature.settings.navigation.SettingsDestination

/**
 * The moves of the shell. A tab keeps its own stack: leaving it saves the stack (`popUpTo(home) { saveState }`) and
 * coming back restores it; a tap on the current tab goes back to its root. The home root is the bottom of every
 * stack, so Back on another tab's root goes home and Back on the home closes the app.
 */
internal class ShellNavigator(private val navController: NavController) : ShellActions {
    /** Shows [tab]: its saved stack, or its root when it is the current tab already. */
    fun openTab(tab: TopLevelTab) {
        if (TopLevelTab.of(navController.currentDestination) == tab) {
            navController.popBackStack(tab.root, inclusive = false)
            return
        }
        navController.navigate(tab.graph) {
            popUpTo<HomeDestination> { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // « Go to album » on that album's own page (or a second tap during the move) opens nothing.
    override fun openAlbum(id: String) {
        if (!navController.isOnTop<AlbumDestination> { it.id == id }) navController.navigate(AlbumDestination(id))
    }

    override fun openArtist(id: String) {
        if (!navController.isOnTop<ArtistDestination> { it.id == id }) navController.navigate(ArtistDestination(id))
    }

    override fun openPlaylist(id: String) {
        if (!navController.isOnTop<PlaylistDestination> { it.id == id }) navController.navigate(PlaylistDestination(id))
    }

    override fun openLibrary(genre: String?, decade: Decade?) {
        // A second tap on the tile while the move is done opens nothing.
        if (TopLevelTab.of(navController.currentDestination) == TopLevelTab.Library) return
        // The library's saved stack goes: the filtered list is its new root.
        navController.clearBackStack<LibraryGraph>()
        navController.navigate(LibraryDestination.of(genre, decade)) {
            popUpTo<HomeDestination> { saveState = true }
        }
    }

    override fun openFavorites() = openTab(TopLevelTab.Favorites)

    override fun openSettings() {
        navController.navigate(SettingsDestination()) { launchSingleTop = true }
    }

    override fun back() {
        navController.popBackStack()
    }

    override fun serverSaved() {
        navController.navigate(HomeGraph) {
            popUpTo<AddServerDestination> { inclusive = true }
        }
    }

    /** The server is gone: the add-server form, alone on the back stack, and no saved tab stack left. */
    fun sessionEnded(event: SessionEvent) {
        val destination = when (event) {
            is SessionEvent.CredentialsRejected ->
                AddServerDestination(address = event.address, username = event.username, credentialsRejected = true)
            SessionEvent.SignedOut -> AddServerDestination()
        }
        // Clearing a saved stack restores it on top of the current one, then pops it; a stack whose first page is
        // not a graph (a home album saved while on another tab) can stay on top. Clear first, while the old stack is
        // still there, then pop everything: nothing of the old session survives either way.
        TopLevelTab.entries.forEach { navController.clearBackStack(it.graph) }
        navController.navigate(destination) {
            popUpTo(navController.graph.id) { inclusive = true }
        }
    }
}

/** Whether the entry on top is a [T] destination that [same] accepts. */
private inline fun <reified T : Any> NavController.isOnTop(same: (T) -> Boolean): Boolean {
    val entry = currentBackStackEntry ?: return false
    return entry.destination.hasRoute<T>() && same(entry.toRoute<T>())
}
