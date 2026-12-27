package id.rak.app.data.cloud.immich

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import okhttp3.HttpUrl

/** Android runs one VPN at a time, so utiefile uses the Tailscale app that is there instead of bringing its own. */
interface Tailscale {
    val isInstalled: Boolean

    /** Asks the app to connect. There is no answer; whether it helped shows on the network. */
    fun connect()
}

const val TAILSCALE_PACKAGE = "com.tailscale.ipn"

class TailscaleBridge(private val context: Context) : Tailscale {
    override val isInstalled: Boolean
        get() = try { context.packageManager.getPackageInfo(TAILSCALE_PACKAGE, 0); true } catch (_: PackageManager.NameNotFoundException) { false }

    override fun connect() = context.sendBroadcast(
        Intent("com.tailscale.ipn.CONNECT_VPN").setComponent(ComponentName(TAILSCALE_PACKAGE, "com.tailscale.ipn.IPNReceiver"))
            .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES or Intent.FLAG_RECEIVER_FOREGROUND),
    )
}

/** Addresses that only exist inside a tailnet: 100.64/10, fd7a:115c:a1e0::/48, *.ts.net and the short names of MagicDNS. */
fun needsTailscale(url: HttpUrl): Boolean {
    val host = url.host
    val second = host.removePrefix("100.").substringBefore('.').toIntOrNull()
    return host.endsWith(".ts.net") || host.startsWith("fd7a:115c:a1e0:") || '.' !in host && ':' !in host || host.startsWith("100.") && second != null && second in 64..127
}
