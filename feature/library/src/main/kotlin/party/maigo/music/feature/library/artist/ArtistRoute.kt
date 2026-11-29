package party.maigo.music.feature.library.artist

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import party.maigo.music.feature.library.detail.DetailPageAction

/** The artist page: each start of the screen (back from the background included) asks for a silent refresh. */
@Composable
fun ArtistRoute(onBack: () -> Unit, onOpenAlbum: (String) -> Unit, viewModel: ArtistViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.onAction(ArtistAction.Page(DetailPageAction.Opened))
        onStopOrDispose {}
    }
    ArtistScreen(state = state, onAction = viewModel::onAction, onBack = onBack, onOpenAlbum = onOpenAlbum)
}
