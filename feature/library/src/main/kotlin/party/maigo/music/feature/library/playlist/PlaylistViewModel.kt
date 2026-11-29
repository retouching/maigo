package party.maigo.music.feature.library.playlist

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.actions.ItemActions
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.data.detail.DetailRepository
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.feature.library.detail.DetailMenu
import party.maigo.music.feature.library.detail.DetailPage
import party.maigo.music.feature.library.navigation.PlaylistDestination

private const val STOP_TIMEOUT_MILLIS = 5_000L

/**
 * The playlist page of the route's playlist on the current server, read from the cache and refreshed by the shared
 * triggers (start of the screen when stale, return of the network, pull, retry). A page never fetched reads as
 * nothing, so offline it shows the no connection state. A playlist is pinned but never starred; its tracks can be.
 * The names of the music are never logged.
 */
@HiltViewModel
class PlaylistViewModel
@Suppress("LongParameterList")
@Inject
constructor(
    savedStateHandle: SavedStateHandle,
    servers: ServerRepository,
    detail: DetailRepository,
    itemActions: ItemActions,
    connectivity: ConnectivityStatus,
    dispatchers: DispatcherProvider
) : ViewModel() {
    private val playlistId = savedStateHandle.toRoute<PlaylistDestination>().id

    private val page = DetailPage(
        scope = viewModelScope,
        servers = servers,
        connectivity = connectivity,
        observe = { id -> detail.observePlaylist(id, playlistId).map { it?.toUi() }.flowOn(dispatchers.default) },
        refresh = { id, force -> detail.refreshPlaylist(id, playlistId, force) }
    )

    private val menu = DetailMenu(viewModelScope, page.serverId, itemActions)

    val uiState: StateFlow<PlaylistUiState> = combine(page.state, menu.menu, ::PlaylistUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), PlaylistUiState())

    fun onAction(action: PlaylistAction) {
        when (action) {
            is PlaylistAction.Page -> page.onAction(action.action)
            is PlaylistAction.OpenMenu -> menu.open(action.menu)
            PlaylistAction.CloseMenu -> menu.close()
            PlaylistAction.MenuToggleFavorite -> menu.toggleFavorite(uiState.value.menu?.target)
            PlaylistAction.MenuTogglePin -> menu.togglePin(uiState.value.menu?.target)
        }
    }
}
