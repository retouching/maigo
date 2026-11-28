package party.maigo.music.core.data.connectivity

interface ConnectivityMonitor {
    /** True when the active network claims Internet access. */
    fun isOnline(): Boolean
}
