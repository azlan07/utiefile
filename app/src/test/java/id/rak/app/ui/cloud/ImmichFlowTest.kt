package id.rak.app.ui.cloud

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import id.rak.app.MainActivity
import id.rak.app.MusicSamples
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Immich from finger to server. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class ImmichFlowTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val fx = CloudFixture {
        MusicSamples.withoutPictures()
        file("DCIM/pantai.jpg", "pantai")
        file("DCIM/baru.jpg", "baru")
        file("DCIM/catatan.txt", "x")
        immich.key = KEY
        immich.add("pantai.jpg", "pantai", month = "2026-05-01")
        immich.add("gunung.jpg", "gunung", month = "2026-04-01")
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(fx).around(compose)

    private val address get() = fx.immich.server.url.toString()

    private fun openPage() = compose.press("Immich")
    private fun type(tag: String, text: String) = compose.onNodeWithTag(tag).performTextReplacement(text)
    private fun connect() {
        openPage()
        type("address-tailscale", address)
        type("api-key", KEY)
        compose.press("Simpan dan uji")
        compose.wait("Tersambung lewat Tailscale")
    }
    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test // AC-20-5
    fun `after connecting only the end of the key is shown`() {
        connect()
        compose.wait("Server 4.0.1, menjawab dalam", part = true)
        compose.wait("••••••••3f9a")
        assertTrue(compose.onAllNodes(hasText(KEY, substring = true)).fetchSemanticsNodes().isEmpty())
        val stored = fx.app.filesDir.walk().filter { it.isFile }.joinToString { it.readBytes().decodeToString() }
        assertTrue("the key is on the disk", KEY !in stored)
    }

    @Test // AC-20-4
    fun `an open address on the internet is turned down before anything is kept`() {
        openPage()
        type("address-tailscale", "http://foto.contoh.com")
        type("api-key", KEY)
        compose.press("Simpan dan uji")
        compose.wait("Alamat di internet harus memakai https.")
        assertNull(runBlocking { fx.app.container.cloud.settings.immich.first() }.tailscale)
    }

    @Test
    fun `the library shows months and albums, and a photo fills the screen`() {
        connect()
        compose.tap("Buka pustaka")
        compose.wait("Mei 2026")
        compose.wait("April 2026")
        compose.wait("2 foto, tersambung lewat Tailscale")
        compose.wait(hasContentDescription("Foto, 3 Mei", substring = true))
        compose.onAllNodesWithContentDescription("Foto, 3 Mei", substring = true).onFirst().performClick()
        compose.wait(hasTestTag("viewer"))
        compose.tapIcon("Unduh yang asli")
        compose.until { fx.text("Pictures/Immich/pantai.jpg") == "pantai" }
        back()
        compose.waitGone(hasTestTag("viewer"))
        compose.tap("Album")
        compose.tap("Keluarga")
        compose.wait("Keluarga")
        back()
        compose.wait("3 foto")
    }

    @Test // AC-19-2
    fun `photos that are there already are not sent again`() {
        connect()
        back()
        compose.onNodeWithTag("tab-Files").performClick()
        compose.tap("DCIM")
        compose.hold("pantai.jpg")
        compose.tap("baru.jpg")
        compose.tap("Lainnya")
        compose.tap("Unggah ke Immich")
        compose.wait("1 file diunggah ke Immich, 1 sudah ada")
        assertEquals(1, fx.immich.uploads.size)
        compose.hold("pantai.jpg")
        compose.tap("Lainnya")
        compose.tap("Unggah ke Immich")
        compose.wait("Sudah ada di Immich: 1 file")
    }

    @Test // AC-19-3
    fun `on mobile data an upload waits for Wi-Fi`() {
        connect()
        back()
        fx.networks.become(wifi = false, vpn = true)
        compose.onNodeWithTag("tab-Files").performClick()
        compose.tap("DCIM")
        compose.hold("baru.jpg")
        compose.tap("Lainnya")
        compose.tap("Unggah ke Immich")
        compose.wait("Menunggu Wi-Fi")
        assertTrue(fx.immich.uploads.isEmpty())
        compose.tap("Lanjut di latar belakang")
        compose.waitGone(hasText("Lanjut di latar belakang"))
        compose.wait("Menunggu Wi-Fi") // the bar above the dock says why nothing moves
        fx.networks.become(wifi = true, vpn = true)
        compose.wait("1 file diunggah ke Immich")
        assertEquals(1, fx.immich.uploads.size)
    }

    @Test
    fun `without a connection the way there leads through the settings`() {
        compose.onNodeWithTag("tab-Files").performClick()
        compose.tap("DCIM")
        compose.hold("pantai.jpg")
        compose.tap("Lainnya")
        compose.tap("Unggah ke Immich")
        compose.wait("Sambungan Immich")
    }

    @Test // AC-20-3
    fun `trouble in the library offers the way out`() {
        connect()
        fx.immich.server.dead = true
        fx.networks.become(wifi = false, vpn = true)
        compose.wait("Server tidak menjawab")
        back()
        compose.press("Immich")
        compose.wait("Tailscale tersambung, tapi server tidak menjawab. Cek apakah server menyala.")
        fx.immich.server.dead = false
        compose.tap("Coba lagi")
        compose.wait("Mei 2026")
    }

    @Test
    fun `a key that may too little leads to the list of permissions`() {
        connect()
        fx.immich.missing = "asset.read"
        compose.tap("Buka pustaka")
        compose.wait("Kunci API belum punya izin asset.read.")
        compose.tap("Lihat petunjuk")
        compose.wait("Membuat kunci API")
        compose.wait("albumAsset.create")
    }

    @Test
    @Config(qualifiers = "w360dp-h560dp-xhdpi")
    fun `a refused key is replaced on the spot`() {
        connect()
        fx.immich.key = "kunci-yang-baru-0123-9z9z"
        compose.press("Uji lagi")
        compose.wait("Kunci API ditolak")
        compose.press("Ganti kunci")
        compose.onNodeWithTag("api-key").assertIsFocused()
        type("api-key", fx.immich.key)
        compose.onNodeWithText("Hanya lewat Wi-Fi").performScrollTo()
        compose.press("Simpan dan uji")
        compose.wait("Tersambung lewat Tailscale")
        compose.waitForIdle()
        compose.onNodeWithText("Sambungan Immich").assertIsDisplayed() // the page is back at its top, where the answer is
        compose.wait("••••••••9z9z")
    }

    @Test
    fun `an album for uploads is chosen, and disconnecting forgets everything`() {
        connect()
        compose.press("Album tujuan")
        compose.tap("Keluarga")
        compose.until { runBlocking { fx.app.container.cloud.settings.immich.first() }.albumId == "a1" }
        compose.press("Putuskan Immich")
        compose.tap("Putuskan")
        compose.wait("Simpan dan uji")
        val left = runBlocking { fx.app.container.cloud.settings.immich.first() }
        assertEquals(listOf(null, null, false, null), listOf(left.tailscale, left.home, left.hasKey, left.albumId))
        assertNull(runBlocking { fx.app.container.cloud.settings.immichKey() })
    }

    @Test // AC-19-1
    fun `of 20,000 photos only the months on screen are read`() {
        repeat(200) { month -> repeat(100) { fx.immich.add("$month-$it.jpg", month = "%04d-%02d-01".format(2025 - month / 12, 12 - month % 12)) } }
        connect()
        compose.tap("Buka pustaka")
        compose.wait("20.002 foto, tersambung lewat Tailscale")
        compose.wait(hasContentDescription("Foto, ", substring = true))
        val asked = { fx.immich.server.requests.filter { it.path == "/api/timeline/bucket" }.map { it.query["timeBucket"] } }
        compose.until { asked().isNotEmpty() }
        assertTrue("${asked()}", asked().size <= 4)
        val before = asked().size
        compose.onNodeWithTag("timeline").performScrollToIndex(15_000)
        compose.until { asked().size > before }
        compose.waitForIdle()
        assertTrue("${asked()}", asked().size <= 8)
    }

    private companion object {
        const val KEY = "rahasia-sekali-0123456789-3f9a"
    }
}
