package party.maigo.music.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import party.maigo.music.core.model.library.Decade

/**
 * The home. Rejected credentials leave it through the shared session events, collected by the root navigation. The
 * callbacks open the pages: the library receives the genre or the decade a tile or a card stands for.
 */
@Suppress("LongParameterList")
@Composable
fun HomeRoute(
    onOpenSettings: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenLibrary: (genre: String?, decade: Decade?) -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.onAction(HomeAction.Opened)
        onStopOrDispose {}
    }
    HomeScreen(
        state = state,
        onAction = viewModel::onAction,
        onOpenSettings = onOpenSettings,
        onOpenFavorites = onOpenFavorites,
        onOpenAlbum = onOpenAlbum,
        onOpenArtist = onOpenArtist,
        onOpenPlaylist = onOpenPlaylist,
        onOpenLibrary = onOpenLibrary
    )
}
