package party.maigo.music.feature.library.artist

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
import party.maigo.music.feature.library.navigation.ArtistDestination

private const val STOP_TIMEOUT_MILLIS = 5_000L

/**
 * The artist page of the route's artist on the current server, read from the cache and refreshed by the shared
 * triggers (start of the screen when stale, return of the network, pull, retry). A page never fetched reads as
 * nothing even when the artist row is cached by another page, so offline it shows the no connection state. The
 * names of the music are never logged.
 */
@HiltViewModel
class ArtistViewModel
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
    private val artistId = savedStateHandle.toRoute<ArtistDestination>().id

    private val page = DetailPage(
        scope = viewModelScope,
        servers = servers,
        connectivity = connectivity,
        observe = { id -> detail.observeArtist(id, artistId).map { it?.toUi() }.flowOn(dispatchers.default) },
        refresh = { id, force -> detail.refreshArtist(id, artistId, force) }
    )

    private val menu = DetailMenu(viewModelScope, page.serverId, itemActions)

    val uiState: StateFlow<ArtistUiState> = combine(page.state, menu.menu, ::ArtistUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ArtistUiState())

    fun onAction(action: ArtistAction) {
        when (action) {
            is ArtistAction.Page -> page.onAction(action.action)
            ArtistAction.ToggleFavorite -> menu.toggleFavorite(loaded()?.menu?.target)
            is ArtistAction.OpenMenu -> menu.open(action.menu)
            ArtistAction.CloseMenu -> menu.close()
            ArtistAction.MenuToggleFavorite -> menu.toggleFavorite(uiState.value.menu?.target)
            ArtistAction.MenuTogglePin -> menu.togglePin(uiState.value.menu?.target)
        }
    }

    private fun loaded(): ArtistUi? = (uiState.value.page.content as? DetailContent.Loaded)?.value
}
