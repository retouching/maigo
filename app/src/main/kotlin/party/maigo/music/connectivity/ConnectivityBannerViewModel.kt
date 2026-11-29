package party.maigo.music.connectivity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.connectivity.ConnectivityState
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.designsystem.component.MaigoConnectivityState

/**
 * State of the connectivity banner, from `ConnectivityStatus.state`. It starts `Hidden` online, else on the grey state
 * of the connection. A grey state (`NoConnection`, `ServerUnreachable`) switches directly to the other one. Coming
 * back online shows the green step that names the state that ended (`BackOnline` or `ServerBackOnline`) for
 * [BACK_ONLINE_MILLIS], then `Hidden`; the green step only follows a grey state that was shown, and a new grey state
 * during it replaces it.
 */
@HiltViewModel
class ConnectivityBannerViewModel @Inject constructor(
    private val status: ConnectivityStatus,
    private val dispatchers: DispatcherProvider
) : ViewModel() {
    private val mutableState = MutableStateFlow(initial())
    val state: StateFlow<MaigoConnectivityState> = mutableState.asStateFlow()

    private var hideJob: Job? = null

    init {
        viewModelScope.launch(dispatchers.mainImmediate) {
            status.state.collect { connection -> onState(connection) }
        }
    }

    private fun initial() = when (status.current()) {
        ConnectivityState.Online -> MaigoConnectivityState.Hidden
        ConnectivityState.NoConnection -> MaigoConnectivityState.NoConnection
        ConnectivityState.ServerUnreachable -> MaigoConnectivityState.ServerUnreachable
    }

    private fun onState(connection: ConnectivityState) {
        when (connection) {
            ConnectivityState.NoConnection -> show(MaigoConnectivityState.NoConnection)
            ConnectivityState.ServerUnreachable -> show(MaigoConnectivityState.ServerUnreachable)
            ConnectivityState.Online -> when (mutableState.value) {
                MaigoConnectivityState.NoConnection -> backOnline(MaigoConnectivityState.BackOnline)
                MaigoConnectivityState.ServerUnreachable -> backOnline(MaigoConnectivityState.ServerBackOnline)
                else -> Unit
            }
        }
    }

    /** A grey state replaces whatever shows, green step included, without any green step in between. */
    private fun show(state: MaigoConnectivityState) {
        hideJob?.cancel()
        mutableState.value = state
    }

    private fun backOnline(state: MaigoConnectivityState) {
        mutableState.value = state
        hideJob = viewModelScope.launch(dispatchers.main) {
            delay(BACK_ONLINE_MILLIS)
            mutableState.value = MaigoConnectivityState.Hidden
            hideJob = null
        }
    }

    private companion object {
        const val BACK_ONLINE_MILLIS = 3_000L
    }
}
