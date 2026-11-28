package party.maigo.music.core.data.connectivity

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import javax.inject.Inject

class AndroidConnectivityMonitor @Inject constructor(private val manager: ConnectivityManager?) :
    ConnectivityMonitor {
    override fun isOnline(): Boolean {
        val capabilities = manager?.activeNetwork?.let(manager::getNetworkCapabilities)
        return capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }
}
