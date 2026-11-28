package party.maigo.music.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.net.URI
import java.net.URISyntaxException
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.model.Server

private const val STOP_TIMEOUT_MILLIS = 5_000L

/**
 * Name and version from Room, address and username from the stored credentials (read on `io`).
 * The address shows the host only.
 */
@HiltViewModel
class ProvisionalHomeViewModel @Inject constructor(
    private val repository: ServerRepository,
    dispatchers: DispatcherProvider
) : ViewModel() {
    val uiState: StateFlow<ProvisionalHomeUiState> = repository.observeCurrentServer()
        .filterIsInstance<ServerState.Present>()
        .map { present -> present.server.toUiState() }
        .flowOn(dispatchers.io)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ProvisionalHomeUiState())

    private suspend fun Server.toUiState(): ProvisionalHomeUiState {
        val credentials = (repository.credentials(id) as? AppResult.Success)?.value
        return ProvisionalHomeUiState(
            name = name,
            address = credentials?.baseUrl?.let(::hostOf),
            username = credentials?.username,
            version = listOfNotNull(serverType?.replaceFirstChar { it.uppercase() }, serverVersion)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifEmpty { null }
        )
    }

    private fun hostOf(url: String): String = try {
        URI(url).host ?: url
    } catch (_: URISyntaxException) {
        url
    }
}
