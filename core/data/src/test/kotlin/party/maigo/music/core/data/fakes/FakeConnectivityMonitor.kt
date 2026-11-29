package party.maigo.music.core.data.fakes

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import party.maigo.music.core.data.connectivity.ConnectivityMonitor

class FakeConnectivityMonitor(initial: Boolean = true) : ConnectivityMonitor {
    private val state = MutableStateFlow(initial)

    override val online: StateFlow<Boolean> = state

    override fun isOnline(): Boolean = state.value

    private var generation = 0L

    override fun generation(): Long = generation

    fun setOnline(value: Boolean) {
        if (state.value != value) generation++
        state.value = value
    }
}
