package party.maigo.music.core.data.connectivity

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import party.maigo.music.core.common.AppLogger

/**
 * Observes the default network for the whole app lifetime: the callback is registered once and
 * never unregistered.
 */
@Singleton
class AndroidConnectivityMonitor @Inject constructor(manager: ConnectivityManager?, private val logger: AppLogger) :
    ConnectivityMonitor {
    private val initial = manager?.activeNetwork?.let(manager::getNetworkCapabilities)
    private val validated = MutableStateFlow(initial.isValidated())
    private val hasInternet = MutableStateFlow(initial.hasInternet())

    /** Written only on the callback thread. */
    private var current: Network? = null

    override val online: StateFlow<Boolean> = validated.asStateFlow()

    init {
        if (manager != null) register(manager)
    }

    override fun isOnline(): Boolean = hasInternet.value

    private fun register(manager: ConnectivityManager) {
        try {
            manager.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                        current = network
                        validated.value = networkCapabilities.isValidated()
                        hasInternet.value = networkCapabilities.hasInternet()
                    }

                    override fun onLost(network: Network) {
                        if (network == current) {
                            current = null
                            validated.value = false
                            hasInternet.value = false
                        }
                    }
                }
            )
        } catch (
            // SecurityException and the callback-limit exception are both runtime exceptions.
            @Suppress("TooGenericExceptionCaught") e: RuntimeException
        ) {
            logger.warn(TAG, "Network callback registration failed: ${e.javaClass.simpleName}")
        }
    }

    private fun NetworkCapabilities?.hasInternet(): Boolean =
        this != null && hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)

    private fun NetworkCapabilities?.isValidated(): Boolean =
        hasInternet() && this?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

    private companion object {
        const val TAG = "Connectivity"
    }
}
