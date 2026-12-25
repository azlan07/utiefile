package id.rak.app.data.cloud.immich

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.rak.app.data.cloud.CloudHttp
import id.rak.app.data.cloud.FakeResponse
import id.rak.app.data.cloud.FakeServer
import id.rak.app.data.cloud.TransferQueue
import id.rak.app.data.db.RakDatabase
import id.rak.app.data.files.FileFixture
import id.rak.app.data.files.Hold
import id.rak.app.data.files.OperationManager
import id.rak.app.data.files.Phase
import id.rak.app.data.files.Summary
import id.rak.app.data.files.TransferError
import id.rak.app.data.files.entryOf
import id.rak.app.data.prefs.CloudSettings
import id.rak.app.data.prefs.SecretStore
import javax.crypto.KeyGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** FR-19 and the way from the address to the key, against servers of both versions (AC-19-4). */
@RunWith(RobolectricTestRunner::class)
class ImmichTest {
    @get:Rule val folder = TemporaryFolder()
    private val database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), RakDatabase::class.java).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val hold = MutableStateFlow<Hold?>(null)
    private val networks = FakeNetworks()
    private lateinit var fx: FileFixture
    private lateinit var settings: CloudSettings
    private lateinit var operations: OperationManager

    private inner class Phone(address: String) {
        val http: CloudHttp by lazy { CloudHttp(listOf(connector)) }
        val api: ImmichApi by lazy { ImmichApi(http) }
        val connector = ImmichConnector(settings, networks, FakeTailscale(isInstalled = false), { url, timeout -> http.probe(url, timeout) }, { api.check() }) { System.nanoTime() / 1_000_000 }
        val transfers by lazy { ImmichTransfers(api, settings, connector::version, fx.operator, fx.disk) { fx.phone.toString() } }
        val queue by lazy { TransferQueue(database.transfers(), operations, fx.operator, listOf(transfers), { _, _ -> hold }, { }) }
        init { runBlocking { settings.setAddresses(null, address); settings.setImmichKey("kunci") } }

        fun upload(vararg names: String) = transfers.upload(queue, names.map { entryOf(fx.phone.resolve(it)) })
    }

    @Before
    fun setUp() {
        fx = FileFixture(folder)
        val secret = KeyGenerator.getInstance("AES").generateKey()
        settings = CloudSettings(PreferenceDataStoreFactory.create { folder.root.resolve("cloud.preferences_pb") }, SecretStore { secret })
        operations = OperationManager(scope, { }, { }, System::currentTimeMillis)
    }

    @After
    fun tearDown() { scope.cancel(); database.close() }

    private suspend fun waitFor(what: (Phase) -> Boolean): Phase = withTimeout(20_000) { operations.operations.mapNotNull { it.lastOrNull()?.phase }.first(what) }
    private suspend fun end() = waitFor { it.ended }

    private fun onBoth(test: suspend (FakeImmich, Phone) -> Unit) {
        for (major in listOf(2, 4)) FakeImmich(major).use { server -> runBlocking { test(server, Phone(server.server.url.toString())) } }
    }

    @Test
    fun `connecting tells the version`() = onBoth { _, phone ->
        val link = phone.connector.connect(again = true) as ImmichLink.Connected
        assertTrue(link.version.toString() in listOf("2.7.5", "4.0.1"))
    }

    @Test // TESTING §2 number 14
    fun `a server that does not say pong never sees the key`() = runBlocking {
        for (answer in listOf(FakeResponse(200, "<html>"), FakeResponse(200, """{"res":"x"}"""), FakeResponse(302, "", mapOf("Location" to "https://contoh.com/")), FakeResponse(401, "{}"))) {
            FakeServer { answer }.use { server ->
                assertEquals(ImmichLink.Failed(ImmichTrouble.NotImmich), Phone(server.url.toString()).connector.connect(again = true))
                assertTrue(server.requests.isNotEmpty())
                assertTrue(server.requests.none { "x-api-key" in it.headers })
            }
        }
    }

    @Test
    fun `a bad key and a missing permission are told apart`() = onBoth { server, phone ->
        server.key = "lain"
        assertEquals(ImmichLink.Failed(ImmichTrouble.KeyRefused), phone.connector.connect(again = true))
        server.key = "kunci"
        server.missing = "user.read"
        assertEquals(ImmichLink.Failed(ImmichTrouble.MissingPermission("user.read")), phone.connector.connect(again = true))
    }

    @Test
    fun `the timeline comes month by month`() = onBoth { server, phone ->
        server.add("a.jpg")
        server.add("b.mp4")
        server.add("c.jpg", month = "2026-04-01")
        assertEquals(listOf(TimeBucket("2026-05-01", 2), TimeBucket("2026-04-01", 1)), phone.api.months(null))
        assertEquals(listOf(Shot("id-0", false, 1_777_781_106_000, null), Shot("id-1", true, 1_777_781_106_000, 62)), phone.api.shots("2026-05-01", null))
        assertEquals(listOf(ImmichAlbum("a1", "Keluarga", 3)), phone.api.albums())
    }

    @Test // AC-19-2, TESTING §2 number 16
    fun `new photos go up once, known ones are reported as such`() = onBoth { server, phone ->
        fx.file(fx.phone.resolve("a.jpg"), "foto a")
        fx.file(fx.phone.resolve("b.jpg"), "foto b")
        server.add("sudah.jpg", content = "foto a")
        settings.setAlbum("a1", "Keluarga")
        server.inAlbum.clear()
        phone.upload("a.jpg", "b.jpg")
        assertEquals(Phase.Done(Summary(done = 1, already = 1)), end())
        assertEquals(2, server.assets.size)
        assertEquals(listOf("a1" to "id-0", "a1" to "id-1"), server.inAlbum)
        assertEquals(1, server.uploads.size)
        operations.dismiss(operations.operations.value.last().id)
    }

    @Test
    fun `an album that is gone does not spoil the upload`() = onBoth { server, phone ->
        fx.file(fx.phone.resolve("a.jpg"), "foto a")
        settings.setAlbum("gone", "Lama")
        phone.upload("a.jpg")
        assertEquals(Phase.Done(Summary(done = 1)), end())
        assertEquals(1, server.assets.size)
        operations.dismiss(operations.operations.value.last().id)
    }

    @Test
    fun `a broken upload is sent again and still makes one photo`() = runBlocking {
        FakeImmich().use { server ->
            fx.file(fx.phone.resolve("a.jpg"), "x".repeat(300_000))
            val phone = Phone(server.server.url.toString())
            phone.connector.connect()
            // The small question about the checksum has a body too. It goes first.
            server.server.partial = null
            server.server.cutBodyAfter = 1_000
            phone.upload("a.jpg")
            assertEquals(Phase.Done(Summary(done = 1)), end())
            assertEquals(300_000, server.assets.single().content.size)
        }
    }

    @Test // AC-19-3
    fun `an upload waits for Wi-Fi`() = runBlocking {
        FakeImmich().use { server ->
            fx.file(fx.phone.resolve("a.jpg"), "foto")
            hold.value = Hold.NoWifi
            Phone(server.server.url.toString()).upload("a.jpg")
            waitFor { (it as? Phase.Running)?.progress?.hold == Hold.NoWifi }
            assertEquals(0, server.server.requests.size)
            hold.value = null
            assertEquals(Phase.Done(Summary(done = 1)), end())
        }
    }

    @Test
    fun `a key without the right to upload stops at once and says why`() = runBlocking {
        FakeImmich().use { server ->
            fx.file(fx.phone.resolve("a.jpg"), "a")
            fx.file(fx.phone.resolve("b.jpg"), "b")
            server.missing = "asset.upload"
            Phone(server.server.url.toString()).upload("a.jpg", "b.jpg")
            assertEquals(Phase.Failed(TransferError.MissingPermission("asset.upload")), end())
            assertEquals(1, server.uploads.size)
            assertEquals(emptyList<Any>(), database.transfers().all())
        }
    }

    @Test
    fun `the original lands in Pictures`() = runBlocking {
        FakeImmich().use { server ->
            server.add("IMG_1.jpg", content = "asli")
            val phone = Phone(server.server.url.toString())
            phone.transfers.download(phone.queue, phone.api.shots("2026-05-01", null))
            assertEquals(Phase.Done(Summary(done = 1)), end())
            assertEquals("asli", fx.tree(fx.phone)["Pictures/Immich/IMG_1.jpg"])
        }
    }

    @Test
    fun `when the address stops answering the other one takes over`() = runBlocking {
        FakeImmich().use { first ->
            FakeImmich().use { second ->
                val phone = Phone(second.server.url.toString())
                settings.setAddresses(first.server.url.toString(), second.server.url.toString())
                phone.connector.connect(again = true)
                Thread.sleep(3_100) // what was found out just now still counts
                first.close()
                first.server.dead = true
                assertEquals(1, phone.api.albums().size)
                assertEquals(false, (phone.connector.link.value as ImmichLink.Connected).viaTailscale)
            }
        }
    }

    @Test
    fun `the key is forgotten with the connection`() = runBlocking {
        FakeImmich().use { server ->
            val phone = Phone(server.server.url.toString())
            phone.connector.connect()
            settings.forgetImmich()
            phone.connector.forget()
            assertNull(phone.connector.credential())
            assertEquals(ImmichLink.Unset, phone.connector.connect())
        }
    }
}
