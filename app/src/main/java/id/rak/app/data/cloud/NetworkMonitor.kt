package id.rak.app.data.cloud

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** [change] grows whenever the phone joins or leaves a network, even if everything else looks the same: the next Wi-Fi is not the last one. */
data class NetworkState(val online: Boolean = false, val wifi: Boolean = false, val vpn: Boolean = false, val change: Int = 0)

interface NetworkMonitor {
    val state: StateFlow<NetworkState>
}

/** Watches from the first use on. A cable counts as Wi-Fi: both are a home network. */
class AndroidNetworks(context: Context) : NetworkMonitor {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val networks = LinkedHashMap<Network, Kind>()
    private val _state = MutableStateFlow(NetworkState())

    override val state: StateFlow<NetworkState> by lazy {
        for (network in listOfNotNull(connectivity.activeNetwork)) connectivity.getNetworkCapabilities(network)?.let { put(network, it) } // the callbacks come a little later
        val request = NetworkRequest.Builder().removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        connectivity.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = put(network, capabilities)
            override fun onLost(network: Network) = change { networks.remove(network) }
        })
        _state.asStateFlow()
    }

    private enum class Kind { Wifi, Vpn, Other }

    private fun put(network: Network, capabilities: NetworkCapabilities) = change {
        networks[network] = when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> Kind.Vpn // it also names the network below it
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Kind.Wifi
            else -> Kind.Other
        }
    }

    @Synchronized
    private fun change(act: () -> Unit) {
        val before = networks.toMap()
        act()
        // Signal strength and speed are reported all the time and mean nothing here.
        if (networks == before) return
        val kinds = networks.values
        _state.update { NetworkState(online = kinds.any { it != Kind.Vpn }, wifi = Kind.Wifi in kinds, vpn = Kind.Vpn in kinds, change = it.change + 1) }
    }
}
