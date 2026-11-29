package party.maigo.music.feature.library.playlist

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import party.maigo.music.feature.library.detail.DetailPageAction

/** The playlist page: each start of the screen (back from the background included) asks for a silent refresh. */
@Composable
fun PlaylistRoute(
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    viewModel: PlaylistViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.onAction(PlaylistAction.Page(DetailPageAction.Opened))
        onStopOrDispose {}
    }
    PlaylistScreen(
        state = state,
        onAction = viewModel::onAction,
        onBack = onBack,
        onOpenAlbum = onOpenAlbum,
        onOpenArtist = onOpenArtist
    )
}
