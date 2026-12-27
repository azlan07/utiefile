package id.rak.app.ui.vault

import android.content.Intent
import android.view.WindowManager
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import id.rak.app.MainActivity
import id.rak.app.Outside
import id.rak.app.data.vault.FakeDeviceLock
import id.rak.app.data.vault.VaultState
import id.rak.app.ui.cloud.CloudFixture
import id.rak.app.ui.cloud.hold
import id.rak.app.ui.cloud.pick
import id.rak.app.ui.cloud.press
import id.rak.app.ui.cloud.tap
import id.rak.app.ui.cloud.tapIcon
import id.rak.app.ui.cloud.until
import id.rak.app.ui.cloud.wait
import id.rak.app.ui.cloud.waitGone
import java.io.File
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** From the menu of a file into the vault and back, with real files and real encryption. Only the finger is played. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h740dp")
class VaultFlowTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val device = FakeDeviceLock()
    private val phone = CloudFixture {
        file("Dokumen/surat.pdf", "isi surat")
        file("Dokumen/lain.txt", "biasa")
        app.outside = { object : Outside(app) { override val deviceLock = device } }
    }

    @get:Rule val rules: RuleChain = RuleChain.outerRule(phone).around(compose)

    private val vault get() = phone.app.container.vault
    private fun type(label: String, text: String) = compose.onAllNodes(hasSetTextAction() and hasText(label)).onLast().performTextReplacement(text) // the one in the sheet
    private fun locked() = phone.root.resolve(".utiefile-terkunci").listFiles().orEmpty().filter { it.extension == "utk" }

    private fun openDocuments() {
        compose.wait(hasTestTag("tab-Files"))
        compose.onNodeWithTag("tab-Files").performClick()
        compose.tap("Dokumen")
    }

    private fun lock(name: String) {
        if (name.endsWith(".png")) compose.pick(name) else compose.hold(name)
        compose.tap("Lainnya")
        compose.press("Kunci")
    }

    private fun create() {
        compose.wait("Buat folder terkunci")
        type("Kata sandi", "kata sandi")
        type("Ulangi kata sandi", "kata sandi")
        compose.press("Buat folder terkunci")
    }

    @Test // AC-23-1, AC-23-4, AC-23-7
    fun `a file is locked, looked at and given back`() {
        openDocuments()
        lock("surat.pdf")
        create()
        compose.tap("Kata sandi saja") // no to the finger for now
        compose.wait("Kunci 1 file?")
        assertEquals("nothing happens before the yes", "isi surat", phone.text("Dokumen/surat.pdf"))
        compose.press("Kunci")
        compose.until { phone.text("Dokumen/surat.pdf") == null }
        compose.wait("1 file dikunci")
        assertEquals(1, locked().size)
        compose.wait("1 file, 9 B")
        compose.wait("surat.pdf")
        assertTrue(compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)

        compose.tap("surat.pdf")
        var sent: Intent? = null
        compose.until { sent = shadowOf(compose.activity).nextStartedActivity ?: sent; sent != null }
        assertEquals(Intent.ACTION_VIEW, sent!!.action)
        assertTrue("${sent!!.data}", sent!!.data!!.path!!.startsWith("/vault/"))
        val copies = { phone.app.cacheDir.resolve("vault").walk().filter(File::isFile).toList() }
        assertEquals("isi surat", copies().single().readText())

        compose.hold("surat.pdf")
        compose.tap("Kembalikan")
        compose.until { phone.text("Dokumen/surat.pdf") == "isi surat" }
        compose.wait("Belum ada isinya")
        assertEquals(0, locked().size)

        compose.tapIcon("Kembali")
        compose.wait("lain.txt")
        compose.until { vault.state.value is VaultState.Locked && copies().isEmpty() }
        assertTrue(compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE == 0)
    }

    @Test
    fun `the phone's own lock opens it, the password still does`() {
        openDocuments()
        lock("surat.pdf")
        create()
        compose.tap("Nyalakan")
        compose.wait("Kunci HP bisa membuka folder ini.")
        assertEquals(1, device.asked)
        compose.press("Batal")
        compose.tapIcon("Kembali")
        compose.until { vault.state.value is VaultState.Locked }
        assertEquals("isi surat", phone.text("Dokumen/surat.pdf"))

        device.answers = false
        compose.onNodeWithTag("tab-Home").performClick()
        compose.press("Terkunci")
        compose.wait("Buka dengan kunci HP") // asked by itself once, and refused
        assertEquals(2, device.asked)
        type("Kata sandi", "salah sekali")
        compose.press("Buka")
        compose.wait("Kata sandinya salah.")
        device.answers = true
        compose.press("Buka dengan kunci HP")
        compose.wait("Belum ada isinya")
        assertEquals(3, device.asked)
    }

    @Test // AC-23-6
    fun `a backup is made, and a tap on it brings everything back`() {
        device.isSet = false
        openDocuments()
        lock("surat.pdf")
        create()
        compose.press("Kunci")
        compose.wait("surat.pdf")
        compose.wait("1 file dikunci")
        compose.tapIcon("Lainnya")
        compose.press("Buat cadangan")
        compose.wait("Pindahkan file itu", part = true)
        compose.press("Simpan ke Download")
        compose.wait("Cadangan disimpan di Download")
        val backup = phone.root.resolve("Download").listFiles()!!.single { it.name.endsWith(".utievault") }
        compose.tapIcon("Kembali")
        compose.until { vault.state.value is VaultState.Locked }

        phone.root.resolve(".utiefile-terkunci").deleteRecursively() // a new phone
        compose.onNodeWithTag("tab-Files").performClick()
        compose.tap("Download")
        compose.tap(backup.name)
        compose.wait("Pulihkan cadangan")
        type("Kata sandi", "kata sandu")
        compose.press("Pulihkan")
        compose.wait("Kata sandinya salah.")
        type("Kata sandi", "kata sandi")
        compose.press("Pulihkan")
        compose.waitGone(hasText("Pulihkan cadangan"))
        compose.wait("1 file dipulihkan")
        compose.wait("surat.pdf")
        assertEquals(1, locked().size)
        assertNull(phone.text("Dokumen/surat.pdf"))
    }

    @Test
    fun `a picture is shown without a copy anywhere`() {
        device.isSet = false
        phone.root.resolve("Dokumen/titik.png").writeBytes(Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg=="))
        openDocuments()
        lock("titik.png")
        create()
        compose.press("Kunci")
        compose.tap("titik.png")
        compose.wait(hasTestTag("locked-photos"))
        assertEquals(0, phone.app.cacheDir.resolve("vault").walk().count(File::isFile))
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitGone(hasTestTag("locked-photos"))
        compose.wait("titik.png")
        compose.hold("titik.png")
        compose.tap("Hapus permanen")
        compose.wait("tidak masuk Sampah", part = true)
        assertEquals(1, locked().size)
        compose.onNode(hasText("Batal")).performClick()
        compose.waitForIdle()
        assertEquals(1, locked().size)
    }
}
