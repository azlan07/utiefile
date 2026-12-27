package id.rak.app.ui.share

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import id.rak.app.MainActivity
import id.rak.app.Outside
import id.rak.app.data.share.LocalAddresses
import id.rak.app.ui.cloud.CloudFixture
import id.rak.app.ui.cloud.hold
import id.rak.app.ui.cloud.press
import id.rak.app.ui.cloud.tap
import id.rak.app.ui.cloud.tapIcon
import id.rak.app.ui.cloud.until
import id.rak.app.ui.cloud.wait
import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** From the menu to the bytes on the other device, over a real line. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class ShareFlowTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @Volatile private var found = listOf<InetAddress>(InetAddress.getByName("127.0.0.1"))
    private val phone = CloudFixture {
        file("Dokumen/tiket.txt", "tiket kereta")
        file("Dokumen/brosur.txt", "brosur")
        app.outside = { object : Outside(app) { override val addresses = LocalAddresses { found } } }
    }

    @get:Rule val rules: RuleChain = RuleChain.outerRule(phone).around(compose)

    private fun send() {
        compose.wait(hasTestTag("tab-Files"))
        compose.onNodeWithTag("tab-Files").performClick()
        compose.tap("Dokumen")
        compose.hold("tiket.txt")
        compose.tap("Lainnya")
        compose.press("Kirim lewat Wi-Fi")
    }

    private fun address(): String {
        compose.wait("127.0.0.1", part = true)
        return compose.onAllNodes(hasText("127.0.0.1", substring = true)).fetchSemanticsNodes().firstNotNullOf { it.config.getOrNull(SemanticsProperties.Text)?.single()?.text }
    }

    private fun get(address: String, path: String): String = Socket("127.0.0.1", address.substringAfter(':').substringBefore('/').toInt()).use { line ->
        line.soTimeout = 5_000
        line.getOutputStream().write("GET /${address.substringAfter('/')}$path HTTP/1.1\r\n\r\n".toByteArray())
        String(line.getInputStream().readBytes())
    }

    @Test // AC-22-1, AC-22-5
    fun `a chosen file can be fetched for as long as the screen is open`() {
        send()
        val address = address()
        val page = get(address, "")
        assertTrue(page, "tiket.txt" in page && "utiefile oleh utiedev" in page)
        assertEquals("tiket kereta", get(address, "f/0").substringAfter("\r\n\r\n"))
        compose.wait("1 unduhan selesai")
        compose.tapIcon("Kembali")
        compose.wait("tiket.txt")
        compose.until { try { get(address, ""); false } catch (_: IOException) { true } }
    }

    @Test // AC-02-9, AC-22-1
    fun `from Home files are chosen first, and the list is still there afterwards`() {
        compose.press("Kirim file")
        compose.wait("Pilih yang mau dikirim")
        compose.tap("tiket.txt")
        compose.wait("Penerima cukup memindai kode")
        compose.onNode(hasText("Kirim") and hasClickAction()).performClick()
        assertEquals("tiket kereta", get(address(), "f/0").substringAfter("\r\n\r\n"))
        compose.tapIcon("Kembali")
        compose.wait("Pilih yang mau dikirim")
        compose.tapIcon("Batal")
        compose.wait("Fitur utama")
    }

    @Test // AC-22-5
    fun `leaving the app closes the line, coming back opens it with the same code`() {
        send()
        val address = address()
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        // While the line closes, Linux may still take a call. It is hung up on without a word.
        assertEquals("", try { get(address, "") } catch (_: IOException) { "" })
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        assertEquals(address.substringAfter('/'), address().substringAfter('/'))
        assertTrue("tiket.txt" in get(address(), ""))
    }

    @Test
    fun `without Wi-Fi it says so and goes on by itself`() {
        found = emptyList()
        send()
        compose.wait("Belum ada jaringan")
        found = listOf(InetAddress.getByName("127.0.0.1"))
        address()
    }
}
