package id.rak.app.data.cloud

import java.net.InetAddress
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** What came of an address that the owner typed. */
sealed interface ServerAddress {
    data class Good(val url: HttpUrl) : ServerAddress
    data object Unreadable : ServerAddress
    /** Without encryption a server on the internet would show the key to everyone on the way. */
    data object NeedsHttps : ServerAddress
}

/** PRD §7.6: `http://` only inside private networks. */
object UrlPolicy {

    /** Keeps scheme, host and port: Immich always lives at the top of its address, and people paste what the browser shows. */
    fun read(text: String): ServerAddress {
        val typed = text.trim()
        val withScheme = when {
            "://" in typed -> typed
            "http://$typed".toHttpUrlOrNull()?.let { isPrivate(it.host) } == true -> "http://$typed"
            else -> "https://$typed"
        }
        val url = withScheme.toHttpUrlOrNull()?.takeIf { typed.isNotEmpty() && ' ' !in typed } ?: return ServerAddress.Unreadable
        if (!isAllowed(url)) return ServerAddress.NeedsHttps
        return ServerAddress.Good(HttpUrl.Builder().scheme(url.scheme).host(url.host).port(url.port).build())
    }

    fun isAllowed(url: HttpUrl) = url.isHttps || isPrivate(url.host)

    private fun isPrivate(host: String): Boolean {
        if (':' in host) return InetAddress.getByName(host).address.let { it.size == 16 && (it.at(0) == 0xFD || it.at(0) == 0xFE && it.at(1) and 0xC0 == 0x80) }
        if (host.all { it.isDigit() || it == '.' }) {
            val parts = host.split('.').map { it.toIntOrNull() ?: return false }
            // Anything but four parts is another way to write an address, and Android would resolve it.
            if (parts.size != 4 || parts.any { it > 255 }) return false
            val (a, b) = parts
            return a == 10 || a == 172 && b in 16..31 || a == 192 && b == 168 || a == 100 && b in 64..127
        }
        if (host.endsWith(".ts.net") || host.endsWith(".local")) return true
        return '.' !in host && !host.startsWith("0x") // a name that only the home router or MagicDNS knows
    }

    private fun ByteArray.at(index: Int) = this[index].toInt() and 0xFF
}
