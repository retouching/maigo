package party.maigo.music.feature.favorites.fakes

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import party.maigo.music.core.data.connectivity.ConnectivityMonitor

class FakeConnectivityMonitor(initial: Boolean = true) : ConnectivityMonitor {
    private val state = MutableStateFlow(initial)

    override val online: StateFlow<Boolean> = state

    override fun isOnline(): Boolean = state.value

    fun setOnline(value: Boolean) {
        state.value = value
    }
}
