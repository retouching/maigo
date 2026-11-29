package party.maigo.music.feature.library.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import party.maigo.music.feature.library.tab.LibraryRoute

/**
 * The library tab. A tap on an album, an artist or a playlist (row, card or pinned tile) opens its page through
 * [onOpenAlbum], [onOpenArtist] or [onOpenPlaylist], as do the « Go to » entries of the menus. The shell around the
 * graph owns the navigation.
 */
fun NavGraphBuilder.libraryScreen(
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit
) {
    composable<LibraryDestination> {
        LibraryRoute(onOpenAlbum = onOpenAlbum, onOpenArtist = onOpenArtist, onOpenPlaylist = onOpenPlaylist)
    }
}
