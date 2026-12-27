package id.rak.app.data.share

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketException

/** Where this phone can be reached by its neighbours: Wi-Fi, its own hotspot, or a cable. Never mobile data and never a VPN. */
fun interface LocalAddresses {
    fun find(): List<InetAddress>
}

object PhoneAddresses : LocalAddresses {
    override fun find(): List<InetAddress> = try {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback && !it.isPointToPoint && isLocal(it.name) }
            .sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
            .flatMap { it.inetAddresses.toList() }
            .filter { it is Inet4Address && it.isSiteLocalAddress }
    } catch (_: SocketException) {
        emptyList()
    }

    /** By name, because Android does not tell which is which. Makers call the hotspot ap, swlan or softap. */
    internal fun isLocal(name: String) = OUTWARD.none { name.startsWith(it) }

    private val OUTWARD = listOf("rmnet", "ccmni", "pdp", "ppp", "tun", "tap", "ipsec", "clat", "v4-", "wwan", "seth", "dummy", "p2p-dev")
}
