package party.maigo.music.core.data.connectivity

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The single answer to « how is the connection? », shared by the banner and the home so they never disagree:
 * [ConnectivityState.NoConnection] when the system reports no usable network ([ConnectivityMonitor.online] false),
 * else [ConnectivityState.ServerUnreachable] when the last server call did not get an answer
 * ([ServerReachability.unreachable]), else [ConnectivityState.Online].
 */
@Singleton
class ConnectivityStatus @Inject constructor(
    private val monitor: ConnectivityMonitor,
    private val reachability: ServerReachability
) {
    /** The device network alone: its return is a reason to refresh. */
    val online: StateFlow<Boolean> get() = monitor.online

    val state: Flow<ConnectivityState> =
        combine(monitor.online, reachability.unreachable, ::stateOf).distinctUntilChanged()

    fun current(): ConnectivityState = stateOf(monitor.online.value, reachability.unreachable.value)

    private fun stateOf(online: Boolean, unreachable: Boolean) = when {
        !online -> ConnectivityState.NoConnection
        unreachable -> ConnectivityState.ServerUnreachable
        else -> ConnectivityState.Online
    }
}
