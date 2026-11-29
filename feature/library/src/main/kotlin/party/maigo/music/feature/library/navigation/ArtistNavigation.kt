package party.maigo.music.feature.library.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import party.maigo.music.feature.library.artist.ArtistRoute

/**
 * The artist page. [onBack] leaves it and [onOpenAlbum] opens an album of its grid. The shell around the graph owns
 * the navigation.
 */
fun NavGraphBuilder.artistScreen(onBack: () -> Unit, onOpenAlbum: (String) -> Unit) {
    composable<ArtistDestination> { ArtistRoute(onBack = onBack, onOpenAlbum = onOpenAlbum) }
}
