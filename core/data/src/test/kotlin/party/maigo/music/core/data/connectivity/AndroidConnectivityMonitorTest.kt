package party.maigo.music.core.data.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import android.net.NetworkRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowConnectivityManager
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetworkInfo
import party.maigo.music.core.testing.RecordingLogger

@RunWith(RobolectricTestRunner::class)
class AndroidConnectivityMonitorTest {
    private lateinit var manager: ConnectivityManager
    private lateinit var shadow: ShadowConnectivityManager
    private val logger = RecordingLogger()
    private val network: Network = ShadowNetwork.newInstance(NETWORK_ID)
    private val vpnNetwork: Network = ShadowNetwork.newInstance(VPN_NETWORK_ID)

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        shadow = shadowOf(manager)
    }

    private fun capabilities(vararg flags: Int): NetworkCapabilities {
        val caps = ShadowNetworkCapabilities.newInstance()
        flags.forEach { shadowOf(caps).addCapability(it) }
        return caps
    }

    @Suppress("DEPRECATION")
    private fun connect(vararg flags: Int) {
        shadow.setActiveNetworkInfo(
            ShadowNetworkInfo.newInstance(
                NetworkInfo.DetailedState.CONNECTED,
                ConnectivityManager.TYPE_WIFI,
                0,
                true,
                NetworkInfo.State.CONNECTED
            )
        )
        shadow.setNetworkCapabilities(manager.activeNetwork, capabilities(*flags))
    }

    private fun fireDefault(block: ConnectivityManager.NetworkCallback.() -> Unit) {
        shadow.networkCallbacks
            .filter { it !is AndroidConnectivityMonitor.NonVpnNetworkCallback }
            .forEach { it.block() }
    }

    private fun fireNonVpn(block: ConnectivityManager.NetworkCallback.() -> Unit) {
        shadow.networkCallbacks.filterIsInstance<AndroidConnectivityMonitor.NonVpnNetworkCallback>()
            .forEach { it.block() }
    }

    private fun vpn(vararg flags: Int): NetworkCapabilities {
        val caps = capabilities(*flags)
        shadowOf(caps).addTransportType(NetworkCapabilities.TRANSPORT_VPN)
        return caps
    }

    private val full = intArrayOf(
        NetworkCapabilities.NET_CAPABILITY_INTERNET,
        NetworkCapabilities.NET_CAPABILITY_VALIDATED
    )

    private val internetOnly = intArrayOf(NetworkCapabilities.NET_CAPABILITY_INTERNET)

    @Test
    fun `a vpn default network without any other network is offline`() {
        val monitor = AndroidConnectivityMonitor(manager, logger)

        fireDefault { onCapabilitiesChanged(vpnNetwork, vpn(*full)) }

        assertFalse(monitor.online.value)
        assertFalse(monitor.isOnline())
    }

    @Test
    fun `a vpn default network over a validated network is online`() {
        val monitor = AndroidConnectivityMonitor(manager, logger)

        fireDefault { onCapabilitiesChanged(vpnNetwork, vpn(*full)) }
        fireNonVpn { onCapabilitiesChanged(network, capabilities(*full)) }

        assertTrue(monitor.online.value)
        assertTrue(monitor.isOnline())
    }

    @Test
    fun `a vpn default network over a network that is not validated is offline but tried`() {
        val monitor = AndroidConnectivityMonitor(manager, logger)

        fireDefault { onCapabilitiesChanged(vpnNetwork, vpn(*full)) }
        fireNonVpn { onCapabilitiesChanged(network, capabilities(*internetOnly)) }

        assertFalse(monitor.online.value)
        assertTrue(monitor.isOnline())
    }

    @Test
    fun `losing the underlying network while the vpn stays goes offline`() {
        val monitor = AndroidConnectivityMonitor(manager, logger)

        fireDefault { onCapabilitiesChanged(vpnNetwork, vpn(*full)) }
        fireNonVpn { onCapabilitiesChanged(network, capabilities(*full)) }
        fireNonVpn { onLost(network) }

        assertFalse(monitor.online.value)
        assertFalse(monitor.isOnline())
    }

    @Suppress("DEPRECATION")
    private fun addWifi(vararg flags: Int) {
        val info = ShadowNetworkInfo.newInstance(
            NetworkInfo.DetailedState.CONNECTED,
            ConnectivityManager.TYPE_WIFI,
            0,
            true,
            NetworkInfo.State.CONNECTED
        )
        shadow.addNetwork(network, info)
        shadow.setNetworkCapabilities(network, capabilities(*flags))
    }

    @Test
    fun `seeds a vpn default over a validated network as online`() {
        connect(*full)
        shadow.setNetworkCapabilities(manager.activeNetwork, vpn(*full))
        addWifi(*full)

        val monitor = AndroidConnectivityMonitor(manager, logger)

        assertTrue(monitor.online.value)
        assertTrue(monitor.isOnline())
    }

    @Test
    fun `seeds a vpn default alone as offline`() {
        connect(*full)
        shadow.setNetworkCapabilities(manager.activeNetwork, vpn(*full))

        val monitor = AndroidConnectivityMonitor(manager, logger)

        assertFalse(monitor.online.value)
        assertFalse(monitor.isOnline())
    }

    @Test
    fun `the underlying network losing validation while the vpn stays is offline but tried`() {
        val monitor = AndroidConnectivityMonitor(manager, logger)

        fireDefault { onCapabilitiesChanged(vpnNetwork, vpn(*full)) }
        fireNonVpn { onCapabilitiesChanged(network, capabilities(*full)) }
        fireNonVpn { onCapabilitiesChanged(network, capabilities(*internetOnly)) }

        assertFalse(monitor.online.value)
        assertTrue(monitor.isOnline())
    }

    @Test
    fun `losing the vpn default goes offline`() {
        val monitor = AndroidConnectivityMonitor(manager, logger)

        fireDefault { onCapabilitiesChanged(vpnNetwork, vpn(*full)) }
        fireNonVpn { onCapabilitiesChanged(network, capabilities(*full)) }
        fireDefault { onLost(vpnNetwork) }

        assertFalse(monitor.online.value)
        assertFalse(monitor.isOnline())
    }

    @Test
    fun `a seeded default is lost even before its first callback`() {
        connect(*full)
        val monitor = AndroidConnectivityMonitor(manager, logger)

        fireDefault { onLost(requireNotNull(manager.activeNetwork)) }

        assertFalse(monitor.online.value)
    }

    @Test
    fun `a vpn network reported to the non vpn callback is ignored`() {
        val monitor = AndroidConnectivityMonitor(manager, logger)

        fireDefault { onCapabilitiesChanged(vpnNetwork, vpn(*full)) }
        fireNonVpn { onCapabilitiesChanged(vpnNetwork, vpn(*full)) }

        assertFalse(monitor.online.value)
    }

    @Test
    fun `a non vpn default network ignores the other networks`() {
        val monitor = AndroidConnectivityMonitor(manager, logger)

        fireDefault { onCapabilitiesChanged(network, capabilities(*full)) }

        assertTrue(monitor.online.value)
        assertTrue(monitor.isOnline())
    }

    @Test
    fun `the generation changes when internet is lost and again when it returns`() {
        val monitor = AndroidConnectivityMonitor(manager, logger)
        val start = monitor.generation()

        fireDefault { onCapabilitiesChanged(network, capabilities(*full)) }
        val up = monitor.generation()
        fireDefault { onLost(network) }
        val down = monitor.generation()
        fireDefault { onCapabilitiesChanged(network, capabilities(*full)) }
        val back = monitor.generation()

        assertTrue(up > start)
        assertTrue(down > up)
        assertTrue(back > down)
    }

    @Test
    fun `the generation stays the same while the internet state does not change`() {
        val monitor = AndroidConnectivityMonitor(manager, logger)
        fireDefault { onCapabilitiesChanged(network, capabilities(*full)) }
        val before = monitor.generation()

        fireDefault { onCapabilitiesChanged(network, capabilities(*internetOnly)) }
        fireDefault { onCapabilitiesChanged(network, capabilities(*full)) }
        fireNonVpn { onCapabilitiesChanged(vpnNetwork, vpn(*full)) }

        assertEquals(before, monitor.generation())
    }

    @Test
    fun `a vpn losing its underlying network changes the generation`() {
        val monitor = AndroidConnectivityMonitor(manager, logger)
        fireDefault { onCapabilitiesChanged(vpnNetwork, vpn(*full)) }
        fireNonVpn { onCapabilitiesChanged(network, capabilities(*full)) }
        val before = monitor.generation()

        fireNonVpn { onLost(network) }

        assertTrue(monitor.generation() > before)
    }

    @Test
    fun `starts offline without a connectivity manager`() {
        val monitor = AndroidConnectivityMonitor(null, logger)

        assertFalse(monitor.online.value)
        assertFalse(monitor.isOnline())
    }

    @Test
    fun `registers the default and the non vpn callbacks once`() {
        AndroidConnectivityMonitor(manager, logger)

        assertEquals(2, shadow.networkCallbacks.size)
    }

    @Test
    fun `reads the initial value at construction`() {
        connect(NetworkCapabilities.NET_CAPABILITY_INTERNET, NetworkCapabilities.NET_CAPABILITY_VALIDATED)

        val monitor = AndroidConnectivityMonitor(manager, logger)

        assertTrue(monitor.online.value)
    }

    @Test
    fun `is offline at construction when the network is not validated`() {
        connect(NetworkCapabilities.NET_CAPABILITY_INTERNET)

        val monitor = AndroidConnectivityMonitor(manager, logger)

        assertFalse(monitor.online.value)
    }

    @Test
    fun `goes offline when the network is lost and online when it returns`() {
        val monitor = AndroidConnectivityMonitor(manager, logger)
        val full = capabilities(
            NetworkCapabilities.NET_CAPABILITY_INTERNET,
            NetworkCapabilities.NET_CAPABILITY_VALIDATED
        )

        fireDefault { onCapabilitiesChanged(network, full) }
        assertTrue(monitor.online.value)
        fireDefault { onLost(network) }
        assertFalse(monitor.online.value)
        fireDefault { onCapabilitiesChanged(network, full) }
        assertTrue(monitor.online.value)
    }

    @Test
    fun `goes offline when validation is lost`() {
        val monitor = AndroidConnectivityMonitor(manager, logger)

        fireDefault {
            onCapabilitiesChanged(
                network,
                capabilities(
                    NetworkCapabilities.NET_CAPABILITY_INTERNET,
                    NetworkCapabilities.NET_CAPABILITY_VALIDATED
                )
            )
        }
        fireDefault { onCapabilitiesChanged(network, capabilities(NetworkCapabilities.NET_CAPABILITY_INTERNET)) }

        assertFalse(monitor.online.value)
        assertTrue(monitor.isOnline())
    }

    @Test
    fun `a network with internet but not validated is offline for the banner but tried by isOnline`() {
        connect(NetworkCapabilities.NET_CAPABILITY_INTERNET)

        val monitor = AndroidConnectivityMonitor(manager, logger)

        assertFalse(monitor.online.value)
        assertTrue(monitor.isOnline())
    }

    @Test
    fun `losing a stale network keeps the current one online`() {
        val monitor = AndroidConnectivityMonitor(manager, logger)
        val full = capabilities(
            NetworkCapabilities.NET_CAPABILITY_INTERNET,
            NetworkCapabilities.NET_CAPABILITY_VALIDATED
        )
        val old = ShadowNetwork.newInstance(OLD_NETWORK_ID)

        fireDefault { onCapabilitiesChanged(old, full) }
        fireDefault { onCapabilitiesChanged(network, full) }
        fireDefault { onLost(old) }

        assertTrue(monitor.online.value)
        assertTrue(monitor.isOnline())
        fireDefault { onLost(network) }
        assertFalse(monitor.online.value)
        assertFalse(monitor.isOnline())
    }

    @Test
    @Config(shadows = [ThrowingShadowConnectivityManager::class])
    fun `a failing registration keeps the initial values and logs the exception type only`() {
        val monitor = AndroidConnectivityMonitor(manager, logger)

        assertFalse(monitor.online.value)
        val entry = logger.entries.single()
        assertEquals(RecordingLogger.Level.WARN, entry.level)
        assertTrue(entry.message.endsWith("SecurityException"))
    }

    @Test
    @Config(shadows = [ThrowingNonVpnShadowConnectivityManager::class])
    fun `a failing non vpn registration keeps the default callback and logs the exception type only`() {
        val monitor = AndroidConnectivityMonitor(manager, logger)

        fireDefault { onCapabilitiesChanged(network, capabilities(*full)) }

        assertTrue(monitor.online.value)
        assertTrue(logger.entries.single().message.endsWith("SecurityException"))
    }

    @Implements(ConnectivityManager::class)
    open class ThrowingNonVpnShadowConnectivityManager : ShadowConnectivityManager() {
        @Implementation
        override fun registerNetworkCallback(
            request: NetworkRequest,
            callback: ConnectivityManager.NetworkCallback
        ): Unit = throw SecurityException("secret detail")
    }

    @Implements(ConnectivityManager::class)
    open class ThrowingShadowConnectivityManager : ShadowConnectivityManager() {
        @Implementation
        override fun registerDefaultNetworkCallback(callback: ConnectivityManager.NetworkCallback): Unit =
            throw SecurityException("secret detail")
    }

    private companion object {
        const val NETWORK_ID = 100
        const val OLD_NETWORK_ID = 101
        const val VPN_NETWORK_ID = 102
    }
}
