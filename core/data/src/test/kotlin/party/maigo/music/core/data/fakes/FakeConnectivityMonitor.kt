package party.maigo.music.core.data.fakes

import party.maigo.music.core.data.connectivity.ConnectivityMonitor

class FakeConnectivityMonitor(var online: Boolean = true) : ConnectivityMonitor {
    override fun isOnline(): Boolean = online
}
