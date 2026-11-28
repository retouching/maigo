package party.maigo.music.core.data.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkInfo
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

    private fun fire(block: ConnectivityManager.NetworkCallback.() -> Unit) {
        shadow.networkCallbacks.forEach { it.block() }
    }

    @Test
    fun `starts offline without a connectivity manager`() {
        val monitor = AndroidConnectivityMonitor(null, logger)

        assertFalse(monitor.online.value)
        assertFalse(monitor.isOnline())
    }

    @Test
    fun `registers the default network callback once`() {
        AndroidConnectivityMonitor(manager, logger)

        assertEquals(1, shadow.networkCallbacks.size)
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

        fire { onCapabilitiesChanged(network, full) }
        assertTrue(monitor.online.value)
        fire { onLost(network) }
        assertFalse(monitor.online.value)
        fire { onCapabilitiesChanged(network, full) }
        assertTrue(monitor.online.value)
    }

    @Test
    fun `goes offline when validation is lost`() {
        val monitor = AndroidConnectivityMonitor(manager, logger)

        fire {
            onCapabilitiesChanged(
                network,
                capabilities(
                    NetworkCapabilities.NET_CAPABILITY_INTERNET,
                    NetworkCapabilities.NET_CAPABILITY_VALIDATED
                )
            )
        }
        fire { onCapabilitiesChanged(network, capabilities(NetworkCapabilities.NET_CAPABILITY_INTERNET)) }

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

        fire { onCapabilitiesChanged(old, full) }
        fire { onCapabilitiesChanged(network, full) }
        fire { onLost(old) }

        assertTrue(monitor.online.value)
        assertTrue(monitor.isOnline())
        fire { onLost(network) }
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

    @Implements(ConnectivityManager::class)
    open class ThrowingShadowConnectivityManager : ShadowConnectivityManager() {
        @Implementation
        override fun registerDefaultNetworkCallback(callback: ConnectivityManager.NetworkCallback): Unit =
            throw SecurityException("secret detail")
    }

    private companion object {
        const val NETWORK_ID = 100
        const val OLD_NETWORK_ID = 101
    }
}
