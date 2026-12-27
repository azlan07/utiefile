package id.rak.app.data.cloud.immich

import id.rak.app.data.cloud.BadAnswer
import id.rak.app.data.cloud.CloudSite
import id.rak.app.data.cloud.Credential
import id.rak.app.data.cloud.HostRefused
import id.rak.app.data.cloud.HttpFailure
import id.rak.app.data.cloud.NetworkMonitor
import id.rak.app.data.cloud.parse
import id.rak.app.data.prefs.CloudSettings
import id.rak.app.data.prefs.ImmichSettings
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.net.ProtocolException
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** Requests name the server by this. The real address changes with the network. */
const val IMMICH_HOST = "immich.invalid"

/** Why Immich is not there, PRD §7.5. Each has its own words and its own way out. */
sealed interface ImmichTrouble {
    data object NoTailscale : ImmichTrouble
    data object VpnOff : ImmichTrouble
    /** Tailscale is up, the server is not. */
    data object Silent : ImmichTrouble
    /** The same without any Tailscale in the game. */
    data object SilentAtHome : ImmichTrouble
    data object NotImmich : ImmichTrouble
    data object KeyRefused : ImmichTrouble
    data class MissingPermission(val name: String) : ImmichTrouble
    data object Offline : ImmichTrouble
    /** There is only a home address, and this is not Wi-Fi. */
    data object OnlyAtHome : ImmichTrouble
    /** From Android 17 on an app needs a permission to talk to devices nearby. */
    data object HomeBlocked : ImmichTrouble
}

class ImmichFailure(val trouble: ImmichTrouble) : IOException(trouble.toString())

sealed interface ImmichLink {
    /** No address or no key yet. */
    data object Unset : ImmichLink
    data object Idle : ImmichLink
    /** [wakesTailscale] while utiefile waits for the VPN to come up. */
    data class Trying(val wakesTailscale: Boolean = false) : ImmichLink
    data class Connected(val viaTailscale: Boolean, val millis: Long, val version: ImmichVersion?) : ImmichLink
    data class Failed(val trouble: ImmichTrouble) : ImmichLink
}

@Serializable
data class ImmichVersion(val major: Int, val minor: Int, val patch: Int) {
    override fun toString() = "$major.$minor.$patch"
}

/** Finds the address that works right now, and hands the key to nobody who has not answered like Immich (PRD §7.5). */
class ImmichConnector(
    private val settings: CloudSettings,
    private val networks: NetworkMonitor,
    private val tailscale: Tailscale,
    /** Asks without a key. */
    private val probe: suspend (HttpUrl, timeoutMillis: Long) -> String,
    /** Asks with the key, for the version and whether the key is any good. */
    private val check: suspend () -> ImmichVersion,
    private val mayUseHome: () -> Boolean = { true },
    private val clock: () -> Long,
) : CloudSite {
    private class Spot(val url: HttpUrl, val viaTailscale: Boolean, val millis: Long, val at: Long, val change: Int, val settings: ImmichSettings)
    private class Miss(val trouble: ImmichTrouble, val at: Long, val change: Int, val settings: ImmichSettings)
    @Serializable private class Pong(val res: String)
    private enum class Ping { Pong, Stranger, Silent }

    private val lock = Mutex()
    @Volatile private var spot: Spot? = null
    private var miss: Miss? = null
    private var version: ImmichVersion? = null
    private var wake = false
    /** Only what the latest look finds out is told. */
    private val looks = AtomicInteger()
    private val _link = MutableStateFlow<ImmichLink>(ImmichLink.Idle)
    val link: StateFlow<ImmichLink> = _link.asStateFlow()

    override val host = IMMICH_HOST

    override fun origin(): HttpUrl = runBlocking { locate().url }

    /** There is one key. When the server does not want it, no other will help. */
    override fun credential(refused: Credential?) = if (refused != null) null else runBlocking { settings.immichKey() }?.let { Credential("x-api-key", it) }

    override fun lost(origin: HttpUrl): HttpUrl = runBlocking {
        lock.withLock { spot?.let { if (it.url == origin && clock() - it.at >= JUST_NOW) spot = null } }
        locate().url
    }

    /** For screens that show the connection: finds it, checks the key, and does so again whenever the network or the settings change. */
    suspend fun stayConnected() = combine(networks.state, settings.immich) { network, settings -> network.change to settings.addresses }.distinctUntilChanged().collectLatest { connect() }

    /** [again] when the owner asks for it: nothing that was found out before counts. [wake] is a tap on "Sambungkan": Tailscale is asked even if utiefile may not do so by itself. */
    suspend fun connect(again: Boolean = false, wake: Boolean = false): ImmichLink {
        val look = looks.incrementAndGet()
        if (again || wake) lock.withLock { spot = null; miss = null; this.wake = wake }
        val found = try {
            val spot = locate()
            val version = check()
            this.version = version
            ImmichLink.Connected(spot.viaTailscale, spot.millis, version)
        } catch (failure: ImmichFailure) {
            ImmichLink.Failed(failure.trouble)
        } catch (_: NotSetUp) {
            ImmichLink.Unset
        } catch (_: IOException) {
            ImmichLink.Failed(if (spot?.viaTailscale == true) ImmichTrouble.Silent else ImmichTrouble.SilentAtHome)
        }
        if (look == looks.get()) _link.value = found
        return found
    }

    suspend fun version(): ImmichVersion = version ?: check().also { version = it }

    suspend fun forget() = lock.withLock {
        looks.incrementAndGet()
        spot = null
        miss = null
        version = null
        _link.value = ImmichLink.Unset
    }

    private class NotSetUp : IOException("Immich is not connected")

    private suspend fun locate(): Spot = lock.withLock {
        val settings = settings.immich.first()
        if (!settings.isComplete) throw NotSetUp()
        val change = networks.state.value.change
        spot?.let { if (it.change == change && it.settings.addresses == settings.addresses) return it }
        miss?.let { if (it.change == change && it.settings == settings && clock() - it.at < JUST_NOW) throw ImmichFailure(it.trouble) }
        _link.value = ImmichLink.Trying()
        try {
            search(settings).also {
                spot = it
                miss = null
                _link.value = ImmichLink.Connected(it.viaTailscale, it.millis, version)
            }
        } catch (failure: ImmichFailure) {
            spot = null
            miss = Miss(failure.trouble, clock(), networks.state.value.change, settings)
            _link.value = ImmichLink.Failed(failure.trouble)
            throw failure
        } catch (cancelled: CancellationException) {
            _link.value = ImmichLink.Idle
            throw cancelled
        }
    }

    private suspend fun search(settings: ImmichSettings): Spot {
        val network = networks.state.value
        if (!network.online) throw ImmichFailure(ImmichTrouble.Offline)
        val far = settings.tailscale?.toHttpUrl()
        val home = settings.home?.toHttpUrl()
        var stranger = false

        suspend fun ask(url: HttpUrl, viaTailscale: Boolean, timeout: Long): Spot? {
            val started = clock()
            return when (ping(url, timeout)) {
                Ping.Pong -> Spot(url, viaTailscale, clock() - started, clock(), networks.state.value.change, settings)
                Ping.Stranger -> { stranger = true; null }
                Ping.Silent -> null
            }
        }

        if (far != null) ask(far, viaTailscale = true, FAR_MILLIS)?.let { return it }
        val homeBlocked = home != null && network.wifi && !mayUseHome()
        if (home != null && network.wifi && !homeBlocked) ask(home, viaTailscale = false, HOME_MILLIS)?.let { return it }
        val installed = tailscale.isInstalled
        if (far != null && installed && !network.vpn && (settings.connectTailscale || wake)) {
            _link.value = ImmichLink.Trying(wakesTailscale = true)
            wake = false
            tailscale.connect()
            val end = clock() + WAKE_MILLIS
            while (clock() < end) {
                delay(minOf(WAKE_STEP_MILLIS, end - clock()))
                val left = end - clock()
                if (left > 0) ask(far, viaTailscale = true, minOf(left, FAR_MILLIS))?.let { return it }
            }
        }
        throw ImmichFailure(
            when {
                stranger -> ImmichTrouble.NotImmich
                far != null && !installed && needsTailscale(far) -> ImmichTrouble.NoTailscale
                far != null && installed && !networks.state.value.vpn -> ImmichTrouble.VpnOff
                far != null -> if (installed) ImmichTrouble.Silent else ImmichTrouble.SilentAtHome
                homeBlocked -> ImmichTrouble.HomeBlocked
                !network.wifi -> ImmichTrouble.OnlyAtHome
                else -> ImmichTrouble.SilentAtHome
            },
        )
    }

    private suspend fun ping(url: HttpUrl, timeout: Long): Ping = try {
        if (parse<Pong>(probe(url.newBuilder().addPathSegments("api/server/ping").build(), timeout)).res == "pong") Ping.Pong else Ping.Stranger
    } catch (failure: HttpFailure) {
        if (failure.code >= 500) Ping.Silent else Ping.Stranger // a proxy whose Immich is down
    } catch (_: BadAnswer) {
        Ping.Stranger
    } catch (_: HostRefused) {
        Ping.Stranger
    } catch (_: SSLException) {
        Ping.Stranger
    } catch (_: ProtocolException) {
        Ping.Stranger
    } catch (_: IOException) {
        Ping.Silent
    }

    private val ImmichSettings.addresses get() = Triple(tailscale, home, hasKey)

    private companion object {
        const val FAR_MILLIS = 4_000L
        const val HOME_MILLIS = 1_500L
        const val WAKE_MILLIS = 15_000L
        const val WAKE_STEP_MILLIS = 1_000L
        /** Many pictures ask at the same moment. One search answers them all. */
        const val JUST_NOW = 3_000L
    }
}
