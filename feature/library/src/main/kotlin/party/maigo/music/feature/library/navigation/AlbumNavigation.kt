package party.maigo.music.feature.library.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import party.maigo.music.feature.library.album.AlbumRoute

/**
 * The album page. [onBack] leaves it; [onOpenArtist] opens the album artist (header link, « Aller à l'artiste ») and
 * [onOpenAlbum] the album of a track menu's « Aller à l'album ». The shell around the graph owns the navigation.
 */
fun NavGraphBuilder.albumScreen(onBack: () -> Unit, onOpenArtist: (String) -> Unit, onOpenAlbum: (String) -> Unit) {
    composable<AlbumDestination> {
        AlbumRoute(onBack = onBack, onOpenArtist = onOpenArtist, onOpenAlbum = onOpenAlbum)
    }
}
