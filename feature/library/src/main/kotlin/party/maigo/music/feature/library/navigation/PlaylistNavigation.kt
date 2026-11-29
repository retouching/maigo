package party.maigo.music.feature.library.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import party.maigo.music.feature.library.playlist.PlaylistRoute

/**
 * The playlist page. [onBack] leaves it; [onOpenAlbum] and [onOpenArtist] open what a track menu's « Aller à »
 * entries name. The shell around the graph owns the navigation.
 */
fun NavGraphBuilder.playlistScreen(onBack: () -> Unit, onOpenAlbum: (String) -> Unit, onOpenArtist: (String) -> Unit) {
    composable<PlaylistDestination> {
        PlaylistRoute(onBack = onBack, onOpenAlbum = onOpenAlbum, onOpenArtist = onOpenArtist)
    }
}
