package party.maigo.music.feature.library.tab

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems

/** The library tab: each start of the screen (back from the background included) asks for the genres when stale. */
@Composable
fun LibraryRoute(
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val items = viewModel.pages.collectAsLazyPagingItems()
    LifecycleStartEffect(viewModel) {
        viewModel.onAction(LibraryAction.Opened)
        onStopOrDispose {}
    }
    LibraryScreen(
        state = state,
        items = items,
        onAction = viewModel::onAction,
        onOpenAlbum = onOpenAlbum,
        onOpenArtist = onOpenArtist,
        onOpenPlaylist = onOpenPlaylist
    )
}
