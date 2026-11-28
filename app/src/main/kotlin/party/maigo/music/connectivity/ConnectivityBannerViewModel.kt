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
import party.maigo.music.core.data.connectivity.ConnectivityMonitor
import party.maigo.music.core.designsystem.component.MaigoConnectivityState

/**
 * State of the connectivity banner, from `ConnectivityMonitor.online`. It starts `Hidden` online and `Offline`
 * offline. Losing the network shows `Offline`; regaining it shows `BackOnline` for [BACK_ONLINE_MILLIS], then
 * `Hidden`. `BackOnline` only follows an `Offline` that was shown, and a new loss during it goes back to `Offline`.
 */
@HiltViewModel
class ConnectivityBannerViewModel @Inject constructor(
    private val connectivity: ConnectivityMonitor,
    private val dispatchers: DispatcherProvider
) : ViewModel() {
    private val mutableState = MutableStateFlow(initial())
    val state: StateFlow<MaigoConnectivityState> = mutableState.asStateFlow()

    private var hideJob: Job? = null

    init {
        viewModelScope.launch(dispatchers.mainImmediate) {
            connectivity.online.collect { online -> onOnline(online) }
        }
    }

    private fun initial() =
        if (connectivity.online.value) MaigoConnectivityState.Hidden else MaigoConnectivityState.Offline

    private fun onOnline(online: Boolean) {
        if (!online) {
            hideJob?.cancel()
            mutableState.value = MaigoConnectivityState.Offline
        } else if (mutableState.value == MaigoConnectivityState.Offline) {
            mutableState.value = MaigoConnectivityState.BackOnline
            hideJob = viewModelScope.launch(dispatchers.main) {
                delay(BACK_ONLINE_MILLIS)
                mutableState.value = MaigoConnectivityState.Hidden
                hideJob = null
            }
        }
    }

    private companion object {
        const val BACK_ONLINE_MILLIS = 3_000L
    }
}
