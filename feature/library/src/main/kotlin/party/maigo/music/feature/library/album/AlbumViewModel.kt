package party.maigo.music.feature.library.album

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
import party.maigo.music.feature.library.detail.DetailContent
import party.maigo.music.feature.library.detail.DetailMenu
import party.maigo.music.feature.library.detail.DetailPage
import party.maigo.music.feature.library.navigation.AlbumDestination

private const val STOP_TIMEOUT_MILLIS = 5_000L

/**
 * The album page of the route's album on the current server, read from the cache and refreshed by the shared
 * triggers (start of the screen when stale, return of the network, pull, retry). A page never fetched reads as
 * nothing even when the album row is cached by another page, so offline it shows the no connection state. The
 * names of the music are never logged.
 */
@HiltViewModel
class AlbumViewModel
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
    private val albumId = savedStateHandle.toRoute<AlbumDestination>().id

    private val page = DetailPage(
        scope = viewModelScope,
        servers = servers,
        connectivity = connectivity,
        observe = { id -> detail.observeAlbum(id, albumId).map { it?.toUi() }.flowOn(dispatchers.default) },
        refresh = { id, force -> detail.refreshAlbum(id, albumId, force) }
    )

    private val menu = DetailMenu(viewModelScope, page.serverId, itemActions)

    val uiState: StateFlow<AlbumUiState> = combine(page.state, menu.menu, ::AlbumUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), AlbumUiState())

    fun onAction(action: AlbumAction) {
        when (action) {
            is AlbumAction.Page -> page.onAction(action.action)
            AlbumAction.ToggleFavorite -> menu.toggleFavorite(loaded()?.menu?.target)
            is AlbumAction.OpenMenu -> menu.open(action.menu)
            AlbumAction.CloseMenu -> menu.close()
            AlbumAction.MenuToggleFavorite -> menu.toggleFavorite(uiState.value.menu?.target)
            AlbumAction.MenuTogglePin -> menu.togglePin(uiState.value.menu?.target)
        }
    }

    private fun loaded(): AlbumUi? = (uiState.value.page.content as? DetailContent.Loaded)?.value
}
