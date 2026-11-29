package party.maigo.music.core.data.connectivity

import kotlinx.coroutines.flow.StateFlow

interface ConnectivityMonitor {
    /** True while the default network has Internet access validated by the system (drives the banner). */
    val online: StateFlow<Boolean>

    /**
     * True as soon as a default network with Internet capability exists, validated or not, so a server
     * on a LAN or VPN without Internet is still tried.
     */
    fun isOnline(): Boolean

    /** Changes each time the network gains or loses Internet: a failure seen before a change is no longer current. */
    fun generation(): Long = 0L
}
