package id.rak.app.ui.files

import id.rak.app.RakApp
import android.app.usage.StorageStatsManager
import android.content.Intent
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.Settings
import androidx.activity.BackEventCompat
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import id.rak.app.MainActivity
import id.rak.app.TestAccess
import id.rak.app.data.storage.Scan
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What looks at all files at once: the shelf, the lists by kind, the search, cleaning up, and ZIPs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class WholePhoneFlowTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var root: File

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            TestAccess.freshInstall()
            TestAccess.setFiles(true)
            shadowOf(RuntimeEnvironment.getApplication().getSystemService(StorageStatsManager::class.java)).apply {
                setStorageDeviceFreeAndTotalBytes(StorageManager.UUID_DEFAULT, 43_800_000_000, 128_000_000_000)
            }
            root = Environment.getExternalStorageDirectory()
            file("Download/Undangan rapat.pdf", "undangan")
            file("Dokumen/salinan rapat.pdf", "sama persis"); file("Download/rapat asli.pdf", "sama persis").setLastModified(1_000_000)
            file("DCIM/liburan.jpg", "foto")
            file("Lagu/lagu.mp3", "lagu")
            file(".cache/rapat rahasia.txt", "x")
            ZipOutputStream(root.resolve("Download/arsip.zip").outputStream()).use { zip ->
                for (name in listOf("baca.txt", "gambar/satu.txt")) { zip.putNextEntry(ZipEntry(name)); zip.write(name.toByteArray()); zip.closeEntry() }
            }
        }
    }).around(compose)

    private fun file(path: String, text: String) = root.resolve(path).apply { parentFile!!.mkdirs(); writeText(text) }
    private fun waitFor(matcher: SemanticsMatcher) = compose.waitUntil(8_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    private fun waitForNo(matcher: SemanticsMatcher) = compose.waitUntil(8_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    private fun waitUntil(condition: () -> Boolean) = compose.waitUntil(8_000, condition)
    private fun tap(text: String) { waitFor(hasText(text)); compose.onAllNodesWithText(text)[0].performClick(); compose.waitForIdle() }
    private fun tapIcon(label: String) { waitFor(hasContentDescription(label)); compose.onNodeWithContentDescription(label).performClick(); compose.waitForIdle() }
    private fun select(name: String) = compose.onNodeWithText(name).performSemanticsAction(SemanticsActions.OnLongClick)
    private fun back() {
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }
    private fun spine(name: String) = hasContentDescription(name, substring = true)
    private fun nextIntent(): Intent? = shadowOf(compose.activity).nextStartedActivity

    @Test // AC-02-1, AC-02-2
    fun `the shelf shows what is there and leads to each kind`() {
        waitFor(spine("Aplikasi dan sistem, 84,2 GB")) // the few test files round to nothing
        compose.onNode(spine("Foto, 4 B")).performClick()
        waitFor(hasText("1 file, 4 B"))
        waitFor(hasText("liburan.jpg"))
        compose.onNodeWithTag("folder-title").assertIsDisplayed()
        back()
        compose.onNode(spine("Dokumen, ")).performClick()
        waitFor(hasText("Undangan rapat.pdf"))
        compose.onNodeWithText("rapat rahasia.txt").assertDoesNotExist()
        back()
        compose.onNode(spine("Aplikasi dan sistem")).performClick()
        assertEquals(Settings.ACTION_INTERNAL_STORAGE_SETTINGS, nextIntent()?.action)
        compose.onNode(spine("Musik, ")).performClick()
        waitFor(hasContentDescription("Urutkan lagu"))
    }

    @Test // AC-02-3
    fun `without an SD card there is no box for one`() {
        waitFor(hasText("Internal"))
        compose.onNodeWithText("Kartu SD").assertDoesNotExist()
    }

    @Test
    fun `deleting in a list by kind updates the list at once, and undo brings it back`() {
        waitFor(spine("Foto, 4 B"))
        compose.onNode(spine("Foto, 4 B")).performClick()
        waitFor(hasText("liburan.jpg"))
        select("liburan.jpg")
        tap("Pilih")
        tap("Hapus")
        waitFor(hasText("Tidak ada file di sini"))
        assertFalse(root.resolve("DCIM/liburan.jpg").exists())
        tap("Urungkan")
        waitFor(hasText("liburan.jpg"))
    }

    @Test
    fun `files picked in a list by kind are put down in the File tab`() {
        waitFor(spine("Foto, 4 B"))
        compose.onNode(spine("Foto, 4 B")).performClick()
        waitFor(hasText("liburan.jpg"))
        select("liburan.jpg") // a picture is shown first
        tap("Pilih")
        tap("Pindah")
        tap("Dokumen")
        tap("Pindah ke sini")
        waitUntil { root.resolve("Dokumen/liburan.jpg").exists() }
        assertFalse(root.resolve("DCIM/liburan.jpg").exists())
    }

    @Test // FR-06
    fun `search finds files everywhere, opens their folder, and keeps hidden ones out`() {
        tapIcon("Cari file dan lagu")
        waitFor(hasText("Cari di seluruh HP"))
        compose.onNodeWithTag("search-field").performTextInput("rapat")
        waitFor(hasText("Undangan rapat.pdf"))
        compose.onNodeWithText("rapat rahasia.txt").assertDoesNotExist()
        tap("Foto") // the filter
        waitFor(hasText("Tidak ada yang cocok"))
        tap("Dokumen")
        waitFor(hasText("Undangan rapat.pdf"))
        select("Undangan rapat.pdf")
        waitFor(hasText("1 dipilih"))
        tap("Lainnya")
        tap("Buka lokasi file")
        waitFor(hasTestTag("files"))
        waitFor(hasText("rapat asli.pdf"))
        compose.onNodeWithTag("folder-title").assert(hasText("Download"))
    }

    @Test // AC-09-1, AC-09-2
    fun `duplicates are found, nothing is selected, and one copy always stays`() {
        waitFor(hasText("Cari file yang bisa dihapus"))
        tap("Cari file yang bisa dihapus")
        waitFor(hasText("1 salinan yang isinya sama persis"))
        tap("Duplikat")
        waitFor(hasText("2 file sama, masing-masing 11 B"))
        compose.onNodeWithText("Hapus", substring = true).assertDoesNotExist()
        select("rapat asli.pdf")
        waitFor(hasText("Hapus 1 salinan, 11 B"))
        select("salinan rapat.pdf")
        waitFor(hasText("Ini salinan terakhir, jadi harus tinggal."))
        waitFor(hasText("Hapus 1 salinan, 11 B"))
        tap("Batal memilih")
        tap("Pilih semua salinan")
        tap("Hapus 1 salinan, 11 B")
        waitUntil { !root.resolve("Dokumen/salinan rapat.pdf").exists() }
        assertTrue(root.resolve("Download/rapat asli.pdf").exists())
        waitFor(hasText("Tidak ada duplikat"))
    }

    @Test // FR-08
    fun `a ZIP can be looked into and extracted`() {
        tap("Internal")
        tap("Download")
        tap("arsip.zip")
        waitFor(hasText("2 file, 23 B setelah diekstrak"))
        tap("gambar")
        waitFor(hasText("satu.txt"))
        back()
        waitFor(hasText("baca.txt"))
        tap("Ekstrak semua")
        waitUntil { root.resolve("Download/arsip/gambar/satu.txt").exists() }
        waitFor(hasText("2 file diekstrak ke Download"))
        waitFor(hasText("arsip"))
        assertEquals("baca.txt", root.resolve("Download/arsip/baca.txt").readText())
    }

    @Test
    fun `selected files become a ZIP`() {
        tap("Internal")
        tap("Download")
        waitFor(hasText("rapat asli.pdf"))
        select("rapat asli.pdf"); select("Undangan rapat.pdf")
        tap("Lainnya")
        tap("Jadikan ZIP")
        waitFor(hasText("Download.zip"))
        compose.onNodeWithText("Buat").performClick()
        waitUntil { root.resolve("Download/Download.zip").exists() }
        waitFor(hasText("ZIP berisi 2 file dibuat di Download"))
    }

    @Test
    fun `what was opened comes back on the home screen`() {
        compose.onNodeWithText("Terakhir dibuka").assertDoesNotExist()
        tap("Internal")
        tap("Download")
        tap("arsip.zip")
        waitFor(hasText("Ekstrak semua"))
        back(); back(); back()
        waitFor(hasText("Terakhir dibuka"))
        compose.onNodeWithText("arsip.zip").performScrollTo().performClick()
        waitFor(hasText("Ekstrak semua"))
        assertNull(nextIntent())
    }

    @Test // AC-17-2
    fun `without the Trash a file is gone for good, but only after a question`() {
        tapIcon("Pengaturan")
        waitFor(hasText("Pakai Sampah"))
        compose.onNodeWithText("Pakai Sampah").performScrollTo().performClick()
        waitFor(hasText("File langsung hilang permanen setelah kamu setuju"))
        back()
        tap("Internal"); tap("Download")
        waitFor(hasText("Undangan rapat.pdf"))
        select("Undangan rapat.pdf")
        tap("Hapus")
        waitFor(hasText("Hapus 1 file selamanya?"))
        assertTrue(root.resolve("Download/Undangan rapat.pdf").exists())
        tap("Batal")
        waitForNo(hasText("Hapus 1 file selamanya?"))
        assertTrue(root.resolve("Download/Undangan rapat.pdf").exists())
        tap("Hapus"); tap("Hapus permanen")
        waitFor(hasText("1 item dihapus permanen"))
        assertFalse(root.resolve("Download/Undangan rapat.pdf").exists())
        compose.onNodeWithText("Urungkan").assertDoesNotExist()
        val left = root.walkTopDown().filter { it.name == "Undangan rapat.pdf" }.toList()
        assertEquals("nothing is left behind in the Trash folder either", emptyList<File>(), left)
    }

    @Test // P6-T01
    fun `pulling back from cleaning up already shows Beranda, and leaving stops the search`() {
        compose.onNodeWithTag("tab-Home").performClick()
        tap("Cari file yang bisa dihapus")
        waitFor(hasText("File besar"))
        val dispatcher = compose.activity.onBackPressedDispatcher
        compose.runOnUiThread { dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 400f, 0f, BackEventCompat.EDGE_LEFT)) }
        compose.runOnUiThread { dispatcher.dispatchOnBackProgressed(BackEventCompat(60f, 400f, 0.5f, BackEventCompat.EDGE_LEFT)) }
        waitFor(hasText("Cari file yang bisa dihapus"))
        compose.onNodeWithText("File besar").assertExists()
        compose.runOnUiThread { dispatcher.onBackPressed() }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("File besar")).fetchSemanticsNodes().isEmpty() }
        compose.waitUntil(5_000) { (RuntimeEnvironment.getApplication() as RakApp).container.cleaner.scan.value !is Scan.Running }
    }
}
