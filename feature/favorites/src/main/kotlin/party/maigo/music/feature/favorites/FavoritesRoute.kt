package party.maigo.music.feature.favorites

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** The favorites tab: each start of the screen (back from the background included) asks for a silent refresh. */
@Composable
fun FavoritesRoute(
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    viewModel: FavoritesViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.onAction(FavoritesAction.Opened)
        onStopOrDispose {}
    }
    FavoritesScreen(
        state = state,
        onAction = viewModel::onAction,
        onOpenAlbum = onOpenAlbum,
        onOpenArtist = onOpenArtist
    )
}
