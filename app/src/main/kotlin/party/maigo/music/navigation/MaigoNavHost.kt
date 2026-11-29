package party.maigo.music.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.navigation
import party.maigo.music.core.model.library.Decade
import party.maigo.music.feature.favorites.navigation.FavoritesDestination
import party.maigo.music.feature.favorites.navigation.favoritesScreen
import party.maigo.music.feature.home.navigation.HomeDestination
import party.maigo.music.feature.home.navigation.homeScreen
import party.maigo.music.feature.library.navigation.LibraryDestination
import party.maigo.music.feature.library.navigation.albumScreen
import party.maigo.music.feature.library.navigation.artistScreen
import party.maigo.music.feature.library.navigation.libraryScreen
import party.maigo.music.feature.library.navigation.playlistScreen
import party.maigo.music.feature.search.navigation.SearchDestination
import party.maigo.music.feature.search.navigation.searchScreen
import party.maigo.music.feature.server.navigation.addServerScreen
import party.maigo.music.feature.settings.navigation.settingsScreens

/**
 * Root navigation: the four-tab shell ([MaigoShell]) with the real screens. The start destination is fixed when the
 * host is first shown ([startAtHome] is read once): when the server list changes later, navigation moves explicitly,
 * and only here. When a server is forgotten, the shared session sends one event: rejected credentials open the
 * add-server form with the address, the username and the credentials error, a sign-out opens it empty, and every
 * stack goes, the saved ones of the other tabs included (Back closes the app). The startup state going back to
 * `NeedsServer` at the same time changes no destination: [startAtHome] is not read again.
 */
@Composable
fun MaigoNavHost(startAtHome: Boolean, modifier: Modifier = Modifier, session: SessionViewModel = hiltViewModel()) {
    MaigoShell(startAtHome = startAtHome, sessionEvents = session.events, modifier = modifier)
}

/** What the screens of the shell ask for; every callback of every screen lands here. */
internal interface ShellActions {
    fun openAlbum(id: String)

    fun openArtist(id: String)

    fun openPlaylist(id: String)

    /** The library tab, its stack replaced by a root filtered on [genre] or [decade] (a home genre tile, a card). */
    fun openLibrary(genre: String?, decade: Decade?)

    fun openFavorites()

    fun openSettings()

    /** Leaves the page on top (a detail page's or the settings' back arrow). */
    fun back()

    fun serverSaved()
}

/**
 * The screens declared in the graphs. [FeatureScreens] gives the real ones; tests give stand-ins so the graph, the
 * stacks and the bar run without Hilt. The album, artist and playlist pages are declared once per tab graph.
 */
internal interface ShellScreens {
    fun NavGraphBuilder.addServer(actions: ShellActions)

    fun NavGraphBuilder.home(actions: ShellActions)

    fun NavGraphBuilder.search(actions: ShellActions)

    fun NavGraphBuilder.library(actions: ShellActions)

    fun NavGraphBuilder.favorites(actions: ShellActions)

    fun NavGraphBuilder.album(actions: ShellActions)

    fun NavGraphBuilder.artist(actions: ShellActions)

    fun NavGraphBuilder.playlist(actions: ShellActions)

    /** The settings page, its search and the licenses, which move between each other through [navController]. */
    fun NavGraphBuilder.settings(navController: NavController, actions: ShellActions)
}

/** The real screens of each feature. */
internal object FeatureScreens : ShellScreens {
    override fun NavGraphBuilder.addServer(actions: ShellActions) =
        addServerScreen(onServerSaved = actions::serverSaved)

    override fun NavGraphBuilder.home(actions: ShellActions) = homeScreen(
        onOpenSettings = actions::openSettings,
        onOpenFavorites = actions::openFavorites,
        onOpenAlbum = actions::openAlbum,
        onOpenArtist = actions::openArtist,
        onOpenPlaylist = actions::openPlaylist,
        onOpenLibrary = actions::openLibrary
    )

    override fun NavGraphBuilder.search(actions: ShellActions) =
        searchScreen(onOpenAlbum = actions::openAlbum, onOpenArtist = actions::openArtist)

    override fun NavGraphBuilder.library(actions: ShellActions) = libraryScreen(
        onOpenAlbum = actions::openAlbum,
        onOpenArtist = actions::openArtist,
        onOpenPlaylist = actions::openPlaylist
    )

    override fun NavGraphBuilder.favorites(actions: ShellActions) =
        favoritesScreen(onOpenAlbum = actions::openAlbum, onOpenArtist = actions::openArtist)

    override fun NavGraphBuilder.album(actions: ShellActions) =
        albumScreen(onBack = actions::back, onOpenArtist = actions::openArtist, onOpenAlbum = actions::openAlbum)

    override fun NavGraphBuilder.artist(actions: ShellActions) =
        artistScreen(onBack = actions::back, onOpenAlbum = actions::openAlbum)

    override fun NavGraphBuilder.playlist(actions: ShellActions) =
        playlistScreen(onBack = actions::back, onOpenAlbum = actions::openAlbum, onOpenArtist = actions::openArtist)

    override fun NavGraphBuilder.settings(navController: NavController, actions: ShellActions) =
        settingsScreens(navController = navController, onBack = actions::back)
}

/**
 * The root graph: the add-server screen, then one nested graph per tab. Each graph starts on its tab's screen and
 * declares the album, artist and playlist pages; the home graph also holds the settings. A page is opened with its
 * plain destination (`AlbumDestination(id)`): the controller resolves it in the graph of the current entry first, so
 * it lands in the current tab's stack.
 */
internal fun NavGraphBuilder.maigoGraph(navController: NavController, actions: ShellActions, screens: ShellScreens) {
    with(screens) {
        addServer(actions)
        navigation<HomeGraph>(startDestination = HomeDestination) {
            home(actions)
            pages(screens, actions)
            settings(navController, actions)
        }
        navigation<SearchGraph>(startDestination = SearchDestination) {
            search(actions)
            pages(screens, actions)
        }
        navigation<LibraryGraph>(startDestination = LibraryDestination()) {
            library(actions)
            pages(screens, actions)
        }
        navigation<FavoritesGraph>(startDestination = FavoritesDestination) {
            favorites(actions)
            pages(screens, actions)
        }
    }
}

/** The album, artist and playlist pages, declared in each tab graph. */
private fun NavGraphBuilder.pages(screens: ShellScreens, actions: ShellActions) = with(screens) {
    album(actions)
    artist(actions)
    playlist(actions)
}
