package party.maigo.music.feature.search.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import party.maigo.music.feature.search.SearchRoute

/**
 * The search tab. A tap on an album or an artist (row, or « Go to » entry of a menu) opens its page through
 * [onOpenAlbum] or [onOpenArtist]; a track opens nothing. The shell around the graph owns the navigation.
 */
fun NavGraphBuilder.searchScreen(onOpenAlbum: (String) -> Unit, onOpenArtist: (String) -> Unit) {
    composable<SearchDestination> {
        SearchRoute(onOpenAlbum = onOpenAlbum, onOpenArtist = onOpenArtist)
    }
}
