package id.rak.app.data.cloud.immich

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import id.rak.app.data.cloud.HttpFailure
import id.rak.app.data.prefs.CloudSettings
import id.rak.app.data.prefs.SecretStore
import java.io.IOException
import javax.crypto.KeyGenerator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** PRD §7.5 with a clock and a network that do as they are told. TESTING §2 number 14. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ImmichConnectorTest {
    @get:Rule val folder = TemporaryFolder()
    private val networks = FakeNetworks()
    private var tailscale = FakeTailscale()
    private var mayUseHome = true
    private var check: suspend () -> ImmichVersion = { ImmichVersion(4, 0, 1) }

    /** What answers where: a text, an error, or nobody. */
    private val answers = mutableMapOf<String, () -> String>()
    private val asked = mutableListOf<String>()
    private val far = "http://nas.x.ts.net:2283/"
    private val home = "http://192.168.1.10:2283/"
    private val pong = { """{"res":"pong"}""" }

    private suspend fun TestScope.connector(far: String? = this@ImmichConnectorTest.far, home: String? = this@ImmichConnectorTest.home, wakes: Boolean = true): ImmichConnector {
        val secret = KeyGenerator.getInstance("AES").generateKey()
        val settings = CloudSettings(PreferenceDataStoreFactory.create(scope = backgroundScope) { folder.root.resolve("cloud.preferences_pb") }, SecretStore { secret })
        settings.setAddresses(far, home)
        settings.setImmichKey("kunci")
        settings.setConnectTailscale(wakes)
        return ImmichConnector(settings, networks, tailscale, ::probe, { check() }, { mayUseHome }) { testScheduler.currentTime }
    }

    private suspend fun probe(url: HttpUrl, timeout: Long): String {
        assertEquals("/api/server/ping", url.encodedPath)
        val origin = url.resolve("/").toString()
        asked += origin
        val answer = answers[origin]
        if (answer == null) { delay(timeout); throw IOException("timeout") }
        delay(38)
        return answer()
    }

    private fun trouble(link: ImmichLink) = (link as ImmichLink.Failed).trouble

    @Test
    fun `Tailscale comes first, even at home`() = runTest {
        answers[far] = pong
        answers[home] = pong
        assertEquals(ImmichLink.Connected(viaTailscale = true, millis = 38, ImmichVersion(4, 0, 1)), connector().connect())
        assertEquals(listOf(far), asked)
    }

    @Test
    fun `the home address helps out on Wi-Fi only`() = runTest {
        answers[home] = pong
        tailscale.isInstalled = false
        val connector = connector()
        assertEquals(false, (connector.connect() as ImmichLink.Connected).viaTailscale)
        assertEquals(4_038, testScheduler.currentTime)
        networks.become(wifi = false)
        asked.clear()
        assertEquals(ImmichTrouble.NoTailscale, trouble(connector.connect()))
        assertEquals(listOf(far), asked)
    }

    @Test // AC-20-1
    fun `the address changes by itself with the network`() = runTest {
        answers[home] = pong
        val connector = connector(wakes = false)
        backgroundScope.launch { connector.stayConnected() }
        advanceTimeBy(5_000)
        assertEquals(home, connector.origin().toString())
        answers[far] = pong
        networks.become(wifi = false, vpn = true)
        advanceTimeBy(5_000)
        assertEquals(true, (connector.link.value as ImmichLink.Connected).viaTailscale)
    }

    @Test
    fun `what an earlier look finds out late does not count any more`() = runTest {
        answers[far] = pong
        val connector = connector()
        check = { delay(3_000); throw ImmichFailure(ImmichTrouble.KeyRefused) }
        backgroundScope.launch { connector.connect() }
        advanceTimeBy(1_000)
        check = { ImmichVersion(4, 0, 1) }
        connector.connect(again = true)
        advanceTimeBy(5_000)
        assertTrue("${connector.link.value}", connector.link.value is ImmichLink.Connected)
    }

    @Test // AC-20-2
    fun `a sleeping Tailscale is woken and asked again until it answers`() = runTest {
        networks.become(wifi = false)
        tailscale = FakeTailscale { networks.become(wifi = false, vpn = true) }
        val connector = connector(home = null)
        backgroundScope.launch { delay(9_000); answers[far] = pong }
        val link = backgroundScope.launch { connector.connect() }
        advanceTimeBy(6_000)
        assertEquals(ImmichLink.Trying(wakesTailscale = true), connector.link.value)
        advanceTimeBy(6_000)
        assertTrue(link.isCompleted)
        assertEquals(1, tailscale.asked)
        assertTrue(connector.link.value is ImmichLink.Connected)
    }

    @Test // AC-20-2
    fun `waking Tailscale is given up after 15 seconds`() = runTest {
        networks.become(wifi = false)
        assertEquals(ImmichTrouble.VpnOff, trouble(connector(home = null).connect()))
        assertEquals(4_000L + 15_000, testScheduler.currentTime)
        assertEquals(1, tailscale.asked)
    }

    @Test
    fun `nobody wakes Tailscale unasked when the switch is off`() = runTest {
        val connector = connector(home = null, wakes = false)
        assertEquals(ImmichTrouble.VpnOff, trouble(connector.connect()))
        assertEquals(0, tailscale.asked)
        connector.connect(wake = true)
        assertEquals("a tap is asking", 1, tailscale.asked)
    }

    @Test // AC-20-3
    fun `every cause has its own name`() = runTest {
        val connector = connector(home = null)
        tailscale.isInstalled = false
        assertEquals(ImmichTrouble.NoTailscale, trouble(connector.connect(again = true)))
        tailscale.isInstalled = true
        networks.become(vpn = true)
        assertEquals(ImmichTrouble.Silent, trouble(connector.connect(again = true)))
        for (stranger in listOf({ "<html>" }, { """{"res":"ok"}""" }, { throw HttpFailure(404, "") }, { throw javax.net.ssl.SSLException("") })) {
            answers[far] = stranger
            assertEquals(ImmichTrouble.NotImmich, trouble(connector.connect(again = true)))
        }
        answers[far] = { throw HttpFailure(502, "") }
        assertEquals("a proxy in front of a server that is down", ImmichTrouble.Silent, trouble(connector.connect(again = true)))
        answers[far] = pong
        for (cause in listOf(ImmichTrouble.KeyRefused, ImmichTrouble.MissingPermission("asset.read"))) {
            check = { throw ImmichFailure(cause) }
            assertEquals(cause, trouble(connector.connect(again = true)))
        }
        networks.become(online = false, wifi = false)
        assertEquals(ImmichTrouble.Offline, trouble(connector.connect(again = true)))
    }

    @Test
    fun `with a home address only, Tailscale is not to blame`() = runTest {
        val connector = connector(far = null)
        tailscale.isInstalled = false
        assertEquals(ImmichTrouble.SilentAtHome, trouble(connector.connect()))
        networks.become(wifi = false)
        assertEquals(ImmichTrouble.OnlyAtHome, trouble(connector.connect()))
        networks.become()
        mayUseHome = false
        asked.clear()
        assertEquals(ImmichTrouble.HomeBlocked, trouble(connector.connect()))
        assertEquals(emptyList<String>(), asked)
    }

    @Test
    fun `many pictures at once cause one search`() = runTest {
        networks.become(vpn = true)
        val connector = connector(home = null)
        val calls = List(20) { backgroundScope.launch { connector.connect() } }
        advanceTimeBy(5_000)
        runCurrent()
        assertTrue(calls.all { it.isCompleted })
        assertEquals(1, asked.size)
    }

    @Test
    fun `without a key nothing is asked`() = runTest {
        val connector = connector()
        connector.forget()
        val settings = CloudSettings(PreferenceDataStoreFactory.create(scope = backgroundScope) { folder.root.resolve("empty.preferences_pb") }, SecretStore { error("no key") })
        val empty = ImmichConnector(settings, networks, tailscale, ::probe, { check() }) { testScheduler.currentTime }
        assertEquals(ImmichLink.Unset, empty.connect())
        assertEquals(emptyList<String>(), asked)
    }
}
