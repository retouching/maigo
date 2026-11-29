package party.maigo.music.navigation

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import party.maigo.music.feature.favorites.navigation.FavoritesDestination
import party.maigo.music.feature.home.navigation.HomeDestination
import party.maigo.music.feature.library.navigation.AlbumDestination
import party.maigo.music.feature.library.navigation.ArtistDestination
import party.maigo.music.feature.library.navigation.LibraryDestination
import party.maigo.music.feature.library.navigation.PlaylistDestination
import party.maigo.music.feature.search.navigation.SearchDestination
import party.maigo.music.feature.server.navigation.AddServerDestination
import party.maigo.music.feature.settings.navigation.LicensesDestination
import party.maigo.music.feature.settings.navigation.SettingsDestination
import party.maigo.music.feature.settings.navigation.SettingsSearchDestination

/** The test tag of every stand-in screen. */
internal const val STAND_IN_SCREEN = "screen"

/** Stand-ins that print what they show and hand the shell's actions to the test. */
internal class StandInScreens(private val onActions: (ShellActions) -> Unit) : ShellScreens {
    override fun NavGraphBuilder.addServer(actions: ShellActions) {
        onActions(actions)
        composable<AddServerDestination> { entry ->
            val route = entry.toRoute<AddServerDestination>()
            Screen("add-server:${route.address}|${route.username}|${route.credentialsRejected}")
        }
    }

    override fun NavGraphBuilder.home(actions: ShellActions) {
        onActions(actions)
        composable<HomeDestination> { Screen("home") }
    }

    override fun NavGraphBuilder.search(actions: ShellActions) {
        composable<SearchDestination> { Screen("search") }
    }

    override fun NavGraphBuilder.library(actions: ShellActions) {
        composable<LibraryDestination> { entry ->
            val route = entry.toRoute<LibraryDestination>()
            Screen("library:${route.genre}|${route.decade}")
        }
    }

    override fun NavGraphBuilder.favorites(actions: ShellActions) {
        composable<FavoritesDestination> { Screen("favorites") }
    }

    override fun NavGraphBuilder.album(actions: ShellActions) {
        composable<AlbumDestination> { entry -> Screen("album:${entry.toRoute<AlbumDestination>().id}") }
    }

    override fun NavGraphBuilder.artist(actions: ShellActions) {
        composable<ArtistDestination> { entry -> Screen("artist:${entry.toRoute<ArtistDestination>().id}") }
    }

    override fun NavGraphBuilder.playlist(actions: ShellActions) {
        composable<PlaylistDestination> { entry -> Screen("playlist:${entry.toRoute<PlaylistDestination>().id}") }
    }

    override fun NavGraphBuilder.settings(navController: NavController, actions: ShellActions) {
        composable<SettingsDestination> { Screen("settings") }
        composable<SettingsSearchDestination> { Screen("settings-search") }
        composable<LicensesDestination> { Screen("licenses") }
    }
}

/** A stand-in screen: the text of what it shows, under [STAND_IN_SCREEN]. */
@Composable
private fun Screen(text: String) {
    BasicText(text, Modifier.testTag(STAND_IN_SCREEN))
}
