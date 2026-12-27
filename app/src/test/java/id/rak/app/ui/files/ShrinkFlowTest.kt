package id.rak.app.ui.files

import android.graphics.Bitmap
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import id.rak.app.MainActivity
import id.rak.app.data.shrink.bytes
import id.rak.app.data.shrink.line
import id.rak.app.data.shrink.paperOf
import id.rak.app.data.shrink.paragraph
import id.rak.app.data.shrink.photo
import id.rak.app.data.shrink.wordOf
import id.rak.app.ui.cloud.CloudFixture
import id.rak.app.ui.cloud.hold
import id.rak.app.ui.cloud.press
import id.rak.app.ui.cloud.tap
import id.rak.app.ui.cloud.tapIcon
import id.rak.app.ui.cloud.until
import id.rak.app.ui.cloud.wait
import id.rak.app.ui.cloud.waitGone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Smaller files, in the whole app. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp")
class ShrinkFlowTest {
    private val fx = CloudFixture {
        file("Dokumen/Surat.pdf", "").writeBytes(paperOf(line("Isi surat", 72, 700)))
        file("Dokumen/arsip.zip", "bukan dokumen")
        file("Dokumen/Laporan.docx", "").writeBytes(wordOf(paragraph("Isi laporan")))
        file("Dokumen/catatan.txt", "bukan dokumen")
        file("Gambar/pantai.jpg", "").writeBytes(photo(1_500, 1_000).bytes(Bitmap.CompressFormat.JPEG))
        file("Gambar/ikon.jpg", "").writeBytes(photo(40, 40).bytes(Bitmap.CompressFormat.JPEG))
        file("Unduhan/rusak.pdf", "bukan pdf sama sekali, cuma teks")
    }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(fx).around(compose)

    private fun openFolder(name: String) {
        compose.wait(hasTestTag("tab-Files"))
        compose.onNodeWithTag("tab-Files").performClick()
        compose.tap(name)
    }
    /** The button of a sheet, not what has the same name behind it. */
    private fun confirm(text: String) { compose.waitUntil(8_000) { compose.onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }; compose.onAllNodes(hasText(text) and hasClickAction()).onLast().performClick(); compose.waitForIdle() }
    private fun back() { compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; compose.waitForIdle() }

    @Test // AC-02-9, AC-28-6
    fun `from Home the largest files come first and get smaller`() {
        compose.press("Kecilkan file")
        compose.wait("Ketuk file yang mau dikecilkan")
        compose.tap("pantai.jpg")
        compose.onNodeWithText("ikon.jpg").assertDoesNotExist() // nothing to gain there
        compose.tap("Kecilkan")
        compose.wait("Kecilkan 1 file")
        compose.tap("Kuat")
        compose.wait("Paling kecil. Detail halus di gambar bisa hilang.")
        confirm("Kecilkan")
        compose.wait("Hemat ", part = true)
        val small = fx.root.resolve("Gambar/pantai (kecil).jpg")
        assertTrue(small.length() in 1..fx.root.resolve("Gambar/pantai.jpg").length() / 2)
    }

    @Test // AC-28-7
    fun `replacing asks nothing more and keeps the original in the Trash`() {
        val before = fx.root.resolve("Gambar/pantai.jpg").length()
        openFolder("Gambar")
        compose.hold("pantai.jpg")
        compose.tap("Kecilkan") // straight from the preview
        compose.tap("Ganti file aslinya")
        compose.wait("Aslinya pindah ke Sampah")
        confirm("Kecilkan")
        compose.wait("Hemat ", part = true)
        compose.until { fx.root.resolve("Gambar/pantai.jpg").length() in 1 until before }
        assertFalse(fx.root.resolve("Gambar/pantai (kecil).jpg").exists())
        assertEquals(before, fx.root.resolve(".RakTrash").walk().single { it.name == "pantai.jpg" }.length())
    }

    @Test
    fun `the menu offers only what is possible`() {
        openFolder("Dokumen")
        compose.hold("catatan.txt")
        compose.tap("Lainnya")
        compose.wait("Info")
        compose.onNodeWithText("Kecilkan").assertDoesNotExist()
    }

    @Test
    fun `a ZIP is a file like any other`() {
        openFolder("Dokumen")
        compose.hold("arsip.zip")
        compose.tap("Lainnya")
        compose.wait("Info")
        for (gone in listOf("Ekstrak di sini", "Kecilkan")) compose.onNodeWithText(gone).assertDoesNotExist()
    }

    @Test
    fun `out of a mixed choice only the documents are taken`() {
        openFolder("Dokumen")
        compose.hold("catatan.txt")
        for (name in listOf("Surat.pdf", "Laporan.docx")) compose.tap(name)
        compose.wait("3 dipilih")
        compose.tap("Lainnya")
        compose.tap("Kecilkan")
        compose.wait("Kecilkan 2 file") // the note is not among them
    }

    @Test // AC-28-4
    fun `a file that cannot be read says why`() {
        openFolder("Unduhan")
        compose.hold("rusak.pdf")
        compose.tap("Lainnya")
        compose.tap("Kecilkan")
        compose.wait("Kecilkan 1 file")
        confirm("Kecilkan")
        compose.wait("Dokumen ini rusak, belum selesai diunduh, atau isinya bukan seperti namanya.")
        assertEquals(listOf("rusak.pdf"), fx.root.resolve("Unduhan").list().orEmpty().toList())
        compose.tap("Tutup")
        compose.waitGone(hasContentDescription("persen selesai", substring = true))
    }
}
