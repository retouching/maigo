package party.maigo.music.feature.library.album

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import party.maigo.music.feature.library.detail.DetailPageAction

/** The album page: each start of the screen (back from the background included) asks for a silent refresh. */
@Composable
fun AlbumRoute(
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    viewModel: AlbumViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.onAction(AlbumAction.Page(DetailPageAction.Opened))
        onStopOrDispose {}
    }
    AlbumScreen(
        state = state,
        onAction = viewModel::onAction,
        onBack = onBack,
        onOpenArtist = onOpenArtist,
        onOpenAlbum = onOpenAlbum
    )
}
