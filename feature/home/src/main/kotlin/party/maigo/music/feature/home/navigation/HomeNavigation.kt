package party.maigo.music.feature.home.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import party.maigo.music.core.model.library.Decade
import party.maigo.music.feature.home.HomeRoute

/**
 * The home destination. The callbacks open the other pages, the shell around the graph owns them:
 * [onOpenLibrary] gets the genre of a genre tile or of « Tout voir », or the decade of a decade card.
 */
@Suppress("LongParameterList")
fun NavGraphBuilder.homeScreen(
    onOpenSettings: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenLibrary: (genre: String?, decade: Decade?) -> Unit
) {
    composable<HomeDestination> {
        HomeRoute(
            onOpenSettings = onOpenSettings,
            onOpenFavorites = onOpenFavorites,
            onOpenAlbum = onOpenAlbum,
            onOpenArtist = onOpenArtist,
            onOpenPlaylist = onOpenPlaylist,
            onOpenLibrary = onOpenLibrary
        )
    }
}
