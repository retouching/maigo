package party.maigo.music.core.data.connectivity

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import party.maigo.music.core.common.AppLogger

/**
 * Observes the default network and the non-VPN networks for the whole app lifetime: both callbacks
 * are registered once and never unregistered.
 *
 * An always-on VPN stays the default network, validated, even in airplane mode, so the default
 * network alone cannot tell whether the device is connected. When the default network is a VPN,
 * a non-VPN network must exist too:
 * - [online] (banner): the default network has INTERNET and VALIDATED, and it is not a VPN or at
 *   least one non-VPN network has INTERNET and VALIDATED.
 * - [isOnline] (server calls): the default network has INTERNET, and it is not a VPN or at least
 *   one non-VPN network has INTERNET, so a LAN or VPN server without Internet is still tried.
 *
 * Callbacks may run on binder threads: the shared state is guarded by [lock].
 */
@Singleton
class AndroidConnectivityMonitor @Inject constructor(manager: ConnectivityManager?, private val logger: AppLogger) :
    ConnectivityMonitor {
    private val lock = Any()

    /** Guarded by [lock]. */
    private var defaultNetwork: Network? = null
    private var defaultCapabilities: NetworkCapabilities? = null
    private val nonVpn = HashMap<Network, NetworkCapabilities>()

    private val validated = MutableStateFlow(false)
    private val hasInternet = MutableStateFlow(false)
    private val generationCounter = AtomicLong()

    override val online: StateFlow<Boolean> = validated.asStateFlow()

    init {
        if (manager != null) {
            register(manager)
            seed(manager)
        }
    }

    override fun isOnline(): Boolean = hasInternet.value

    override fun generation(): Long = generationCounter.get()

    /**
     * Runs after the registration: the callbacks' replay wins over the seed (`putIfAbsent`, and the
     * default only when no callback has set it), and only non-VPN networks with INTERNET are seeded,
     * since the request would never report a loss for the others.
     */
    @Suppress("DEPRECATION")
    private fun seed(manager: ConnectivityManager) {
        synchronized(lock) {
            if (defaultNetwork == null) {
                defaultNetwork = manager.activeNetwork
                defaultCapabilities = defaultNetwork?.let(manager::getNetworkCapabilities)
            }
            manager.allNetworks.forEach { network ->
                val caps = manager.getNetworkCapabilities(network)
                if (caps != null && !caps.isVpn() && caps.hasInternet()) nonVpn.putIfAbsent(network, caps)
            }
            publish()
        }
    }

    /** Must be called with [lock] held. */
    private fun publish() {
        val default = defaultCapabilities
        val underlying = nonVpn.values
        val behindVpn = default?.isVpn() == true
        val nowValidated = default.isValidated() && (!behindVpn || underlying.any { it.isValidated() })
        val nowInternet = default.hasInternet() && (!behindVpn || underlying.any { it.hasInternet() })
        if (nowInternet != hasInternet.value) generationCounter.incrementAndGet()
        // Validated implies INTERNET: write in the order that keeps it true for unlocked readers.
        if (nowInternet) {
            hasInternet.value = true
            validated.value = nowValidated
        } else {
            validated.value = nowValidated
            hasInternet.value = false
        }
    }

    private fun register(manager: ConnectivityManager) {
        try {
            manager.registerDefaultNetworkCallback(DefaultNetworkCallback())
        } catch (
            // SecurityException and the callback-limit exception are both runtime exceptions.
            @Suppress("TooGenericExceptionCaught") e: RuntimeException
        ) {
            logger.warn(TAG, "Network callback registration failed: ${e.javaClass.simpleName}")
        }
        try {
            // The builder already adds NOT_VPN, TRUSTED and NOT_RESTRICTED: restricted networks are
            // excluded on purpose.
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            manager.registerNetworkCallback(request, NonVpnNetworkCallback())
        } catch (
            @Suppress("TooGenericExceptionCaught") e: RuntimeException
        ) {
            logger.warn(TAG, "Network callback registration failed: ${e.javaClass.simpleName}")
        }
    }

    internal inner class DefaultNetworkCallback : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            synchronized(lock) {
                defaultNetwork = network
                defaultCapabilities = networkCapabilities
                publish()
            }
        }

        override fun onLost(network: Network) {
            synchronized(lock) {
                if (network == defaultNetwork) {
                    defaultNetwork = null
                    defaultCapabilities = null
                    publish()
                }
            }
        }
    }

    internal inner class NonVpnNetworkCallback : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            synchronized(lock) {
                if (networkCapabilities.isVpn()) nonVpn.remove(network) else nonVpn[network] = networkCapabilities
                publish()
            }
        }

        override fun onLost(network: Network) {
            synchronized(lock) {
                nonVpn.remove(network)
                publish()
            }
        }
    }

    private fun NetworkCapabilities?.hasInternet(): Boolean =
        this != null && hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)

    private fun NetworkCapabilities?.isValidated(): Boolean =
        hasInternet() && this?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

    private fun NetworkCapabilities.isVpn(): Boolean = hasTransport(NetworkCapabilities.TRANSPORT_VPN)

    private companion object {
        const val TAG = "Connectivity"
    }
}
