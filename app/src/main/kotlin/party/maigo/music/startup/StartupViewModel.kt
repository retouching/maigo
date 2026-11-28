package party.maigo.music.startup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.reset.AppDataResetter
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.server.ServerState

/**
 * Startup state machine: `Loading`, then `NeedsServer`, `Ready` or `Failed`, from `observeCurrentServer()`.
 *
 * The state drives the root of the activity, so it is collected for the whole life of the ViewModel instead
 * of `WhileSubscribed`: a restarted collection would replay `Loading` and flash the loader. A failure ends
 * the repository flow, so [retry] and [reset] collect it again.
 */
@HiltViewModel
class StartupViewModel @Inject constructor(
    private val repository: ServerRepository,
    private val resetter: AppDataResetter
) : ViewModel() {
    private val state = MutableStateFlow<StartupState>(StartupState.Loading)
    val uiState: StateFlow<StartupState> = state.asStateFlow()

    private var observation: Job? = null

    // Failed attempts since the last reset: the reset is offered from the second one.
    private var failures = 0

    init {
        observe()
    }

    /** Opens the data again after a failure. Ignored while busy and outside a failure. */
    fun retry() {
        val current = state.value
        if (current !is StartupState.Failed || current.busy) return
        state.value = current.copy(busy = true)
        observe()
    }

    /**
     * Erases the local data, then starts over. Only offered once a retry has failed, never for a full disk;
     * ignored while busy.
     */
    fun reset() {
        val current = state.value
        if (current !is StartupState.Failed || !current.canReset || current.busy) return
        state.value = current.copy(busy = true)
        observation?.cancel()
        viewModelScope.launch {
            when (resetter.reset()) {
                is AppResult.Success -> {
                    failures = 0
                    observe()
                }
                is AppResult.Failure -> state.value = current.copy(busy = false)
            }
        }
    }

    private fun observe() {
        observation?.cancel()
        observation = viewModelScope.launch {
            repository.observeCurrentServer().collect { server ->
                when (server) {
                    // Keeps the loader, or the busy failure screen during a retry.
                    ServerState.Loading -> Unit
                    ServerState.None -> state.value = StartupState.NeedsServer
                    is ServerState.Present -> state.value = StartupState.Ready(server.server)
                    is ServerState.Failed -> {
                        failures++
                        state.value = StartupState.Failed(
                            cause = StartupFailure.from(server.error),
                            retriedOnce = failures > 1,
                            busy = false
                        )
                    }
                }
            }
        }
    }
}
