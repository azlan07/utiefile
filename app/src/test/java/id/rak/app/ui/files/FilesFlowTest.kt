package id.rak.app.ui.files

import androidx.lifecycle.ViewModelProvider
import id.rak.app.ui.components.UiText
import id.rak.app.R
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import id.rak.app.ui.composedDuring
import id.rak.app.MainActivity
import id.rak.app.RakApp
import id.rak.app.TestAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration

/** The File tab from finger to disk: real screens, real files, real database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class FilesFlowTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var root: File

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            TestAccess.freshInstall()
            TestAccess.setFiles(true)
            root = Environment.getExternalStorageDirectory()
            file("Download/tiket.pdf", "tiket baru")
            file("Download/brosur.pdf", "brosur")
            file("Download/.rahasia", "x")
            file("Dokumen/tiket.pdf", "tiket lama")
            file("Lagu/lagu.mp3", "lagu")
        }
    }).around(compose)

    @Before
    fun openFiles() {
        waitFor(hasTestTag("tab-Files"))
        compose.onNodeWithTag("tab-Files").performClick()
        waitFor(hasText("Download"))
    }

    private fun file(path: String, text: String) = root.resolve(path).apply { parentFile!!.mkdirs(); writeText(text) }
    private fun text(path: String) = root.resolve(path).takeIf { it.exists() }?.readText()
    private fun waitFor(matcher: androidx.compose.ui.test.SemanticsMatcher) =
        compose.waitUntil(8_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    private fun waitUntil(condition: () -> Boolean) = compose.waitUntil(8_000, condition)
    private fun open(name: String) { waitFor(hasText(name)); compose.onNodeWithText(name).performClick(); compose.waitForIdle() }
    private fun select(name: String) = compose.onNodeWithText(name).performSemanticsAction(SemanticsActions.OnLongClick)
    private fun title() = compose.onNodeWithTag("folder-title").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.single()?.text
    private fun back() {
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test
    fun `folders open, crumbs and back lead up again`() {
        assertEquals("Memori internal", title())
        waitFor(hasText("1 item")) // what is hidden is not counted
        file("Lagu/Konser/Bandung/1.mp3", "satu")
        open("Lagu"); open("Konser"); open("Bandung")
        waitFor(hasText("1.mp3"))
        compose.onNodeWithText("Lagu").performClick()
        waitFor(hasText("lagu.mp3"))
        assertEquals("Lagu", title())
        back()
        waitFor(hasText("Download"))
        assertEquals("Memori internal", title())
        open("Lagu"); open("Konser")
        waitFor(hasText("Bandung"))
        compose.onNodeWithTag("tab-Files").performClick() // tapping the tab again returns to its start
        waitFor(hasText("Download"))
    }

    @Test // AC-03-2
    fun `going back restores the scroll position`() {
        repeat(40) { file("Banyak/isi $it/a.txt", "a") }
        open("Banyak")
        waitFor(hasText("isi 0"))
        compose.onNodeWithTag("files").performScrollToNode(hasText("isi 30"))
        val before = compose.onNodeWithText("isi 30").fetchSemanticsNode().boundsInRoot
        open("isi 30")
        waitFor(hasText("a.txt"))
        back()
        waitFor(hasText("isi 30"))
        assertEquals(before, compose.onNodeWithText("isi 30").fetchSemanticsNode().boundsInRoot)
    }

    @Test // AC-03-3
    fun `an empty folder says how to fill it, hidden files can be shown`() {
        root.resolve("Kosong").mkdir()
        open("Kosong")
        waitFor(hasText("Folder ini masih kosong"))
        back()
        open("Download")
        waitFor(hasText("brosur.pdf"))
        compose.onNodeWithText(".rahasia").assertDoesNotExist()
        compose.onNodeWithContentDescription("Menu folder").performClick()
        compose.onNodeWithText("Tampilkan file tersembunyi").performClick()
        waitFor(hasText(".rahasia"))
    }

    @Test
    fun `the order is remembered per folder`() {
        open("Download")
        waitFor(hasText("brosur.pdf"))
        val top = { name: String -> compose.onNodeWithText(name).fetchSemanticsNode().boundsInRoot.top }
        assertTrue(top("brosur.pdf") < top("tiket.pdf"))
        compose.onNodeWithContentDescription("Urut menurut Nama, A ke Z").performClick()
        waitFor(hasText("A ke Z"))
        compose.onAllNodesWithText("Nama").fetchSemanticsNodes()
        compose.onNode(hasText("A ke Z")).performClick()
        waitUntil { top("brosur.pdf") > top("tiket.pdf") }
        back()
        open("Download")
        waitFor(hasText("brosur.pdf"))
        assertTrue(top("brosur.pdf") > top("tiket.pdf"))
    }

    @Test // AC-04-1, PRD 7.2
    fun `copying asks about a taken name and keeps both`() {
        open("Download")
        waitFor(hasText("tiket.pdf"))
        select("tiket.pdf"); select("brosur.pdf")
        waitFor(hasText("2 dipilih"))
        compose.onNodeWithText("Salin").performClick()
        back()
        open("Dokumen")
        waitFor(hasText("Salin ke sini"))
        compose.onNodeWithText("Salin ke sini").performClick()
        waitFor(hasText("tiket.pdf sudah ada di Dokumen"))
        compose.onNodeWithText("Terapkan ke semua file yang sama").performClick().assertIsOn()
        compose.onNodeWithText("Simpan keduanya").performClick()
        waitFor(hasText("2 file disalin ke Dokumen"))
        assertEquals("tiket lama", text("Dokumen/tiket.pdf"))
        assertEquals("tiket baru", text("Dokumen/tiket (1).pdf"))
        assertEquals("brosur", text("Dokumen/brosur.pdf"))
        assertEquals("tiket baru", text("Download/tiket.pdf"))
        waitFor(hasText("tiket (1).pdf")) // the open folder follows by itself
    }

    @Test
    fun `moving takes the file along, moving nowhere says so`() {
        open("Lagu")
        waitFor(hasText("lagu.mp3"))
        select("lagu.mp3")
        compose.onNodeWithText("Pindah").performClick()
        compose.onNodeWithText("Pindah ke sini").performClick()
        waitFor(hasText("Filenya memang sudah ada di folder ini"))
        select("lagu.mp3")
        compose.onNodeWithText("Pindah").performClick()
        back()
        open("Dokumen")
        compose.onNodeWithText("Pindah ke sini").performClick()
        waitFor(hasText("1 file dipindah ke Dokumen"))
        assertEquals("lagu", text("Dokumen/lagu.mp3"))
        assertFalse(root.resolve("Lagu/lagu.mp3").exists())
    }

    @Test // FR-05
    fun `deleting can be undone at once or from the Trash`() {
        open("Download")
        waitFor(hasText("tiket.pdf"))
        select("tiket.pdf")
        compose.onNodeWithText("Hapus").performClick()
        waitFor(hasText("1 file dipindah ke Sampah"))
        assertFalse(root.resolve("Download/tiket.pdf").exists())
        compose.onNodeWithText("Urungkan").performClick()
        waitUntil { text("Download/tiket.pdf") == "tiket baru" }
        waitFor(hasText("tiket.pdf"))

        select("tiket.pdf")
        compose.onNodeWithText("Hapus").performClick()
        waitUntil { !root.resolve("Download/tiket.pdf").exists() }
        compose.onNodeWithContentDescription("Menu folder").performClick()
        compose.onNodeWithText("Sampah").performClick()
        waitFor(hasText("10 B, terhapus dalam 30 hari"))
        compose.onNodeWithText("tiket.pdf").performClick()
        compose.onNodeWithText("Pulihkan").performClick()
        waitUntil { text("Download/tiket.pdf") == "tiket baru" }
        waitFor(hasText("Sampah kosong"))
    }

    @Test // FR-05: deleting for good always asks
    fun `emptying the Trash asks first`() {
        open("Download")
        waitFor(hasText("tiket.pdf"))
        select("tiket.pdf")
        compose.onNodeWithText("Hapus").performClick()
        waitUntil { !root.resolve("Download/tiket.pdf").exists() }
        compose.onNodeWithContentDescription("Menu folder").performClick()
        compose.onNodeWithText("Sampah").performClick()
        waitFor(hasText("Kosongkan"))
        compose.onNodeWithText("Kosongkan").performClick()
        waitFor(hasText("Hapus 1 file selamanya?"))
        assertEquals(1, root.resolve(".RakTrash").listFiles()!!.count { it.isDirectory })
        compose.onNodeWithText("Hapus permanen").performClick()
        waitFor(hasText("Sampah kosong"))
        assertEquals(0, root.resolve(".RakTrash").listFiles()!!.count { it.isDirectory })
    }

    @Test // P2-T06
    fun `creating and renaming explain what is wrong with a name`() {
        open("Dokumen")
        waitFor(hasText("tiket.pdf"))
        compose.onNodeWithContentDescription("Buat folder atau file").performClick()
        waitFor(hasText("Folder baru"))
        compose.onNodeWithText("Folder baru").performClick()
        waitFor(hasTestTag("name-field"))
        compose.onNodeWithText("Buat").performClick()
        waitFor(hasText("Isi namanya dulu."))
        compose.onNodeWithTag("name-field").performTextReplacement("a/b")
        waitFor(hasText("Nama tidak boleh berisi /"))
        compose.onNodeWithTag("name-field").performImeAction()
        assertEquals(listOf("tiket.pdf"), root.resolve("Dokumen").list()!!.toList())
        compose.onNodeWithTag("name-field").performTextReplacement("Kuliah")
        compose.onNodeWithText("Buat").performClick()
        waitUntil { root.resolve("Dokumen/Kuliah").isDirectory }
        compose.waitUntil(8_000) { compose.onAllNodes(hasTestTag("name-field")).fetchSemanticsNodes().isEmpty() } // only then can a finger reach the list

        select("tiket.pdf")
        compose.onNodeWithText("Lainnya").performClick()
        waitFor(hasText("Ganti nama"))
        compose.onNodeWithText("Ganti nama").performClick()
        waitFor(hasTestTag("name-field"))
        compose.onNodeWithTag("name-field").performTextReplacement("Kuliah")
        compose.onNodeWithText("Simpan").performClick()
        waitFor(hasText("Nama ini sudah dipakai di folder ini."))
        compose.onNodeWithTag("name-field").performTextReplacement("kereta.pdf")
        compose.onNodeWithText("Simpan").performClick()
        waitUntil { root.resolve("Dokumen/kereta.pdf").exists() }
        assertEquals("tiket lama", text("Dokumen/kereta.pdf"))
    }

    @Test // AC-07-3
    fun `info shows type, size, place and date`() {
        open("Download")
        waitFor(hasText("tiket.pdf"))
        select("tiket.pdf")
        compose.onNodeWithText("Lainnya").performClick()
        waitFor(hasText("Info"))
        compose.onNodeWithText("Info").performClick()
        waitFor(hasText("Dokumen, PDF"))
        waitFor(hasText("10 B"))
        compose.onNodeWithText(root.resolve("Download").path).assertExists()
        compose.onNodeWithText("Diubah").assertExists()
    }

    @Test // AC-07-1
    fun `opening hands exactly that file to another app`() {
        shadowOf(RuntimeEnvironment.getApplication()).checkActivities(false)
        open("Download")
        open("tiket.pdf")
        var started: Intent? = null
        compose.waitUntil(8_000) { shadowOf(compose.activity).nextStartedActivity?.also { started = it } != null }
        val intent = started!!
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("application/pdf", intent.type)
        assertEquals("content", intent.data!!.scheme)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals("tiket baru", compose.activity.contentResolver.openInputStream(intent.data!!)!!.reader().readText())
    }

    @Test // AC-07-1
    fun `without a fitting app the message names the type`() {
        shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true)
        file("Download/surat.docx", "x")
        open("Download")
        open("surat.docx")
        waitFor(hasText("Tidak ada aplikasi di HP ini untuk membuka file DOCX."))
    }

    @Test // AC-07-2
    fun `several files are shared in one go, folders are not`() {
        open("Download")
        waitFor(hasText("tiket.pdf"))
        select("tiket.pdf"); select("brosur.pdf")
        compose.onNodeWithText("Bagikan").performClick()
        compose.waitForIdle()
        @Suppress("DEPRECATION")
        val send = shadowOf(compose.activity).nextStartedActivity.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND_MULTIPLE, send.action)
        @Suppress("DEPRECATION")
        assertEquals(2, send.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)!!.size)
        assertEquals(2, send.clipData!!.itemCount)
        back()
        waitFor(hasText("Dokumen"))
        select("Download")
        compose.onNodeWithText("Bagikan").performClick()
        waitFor(hasText("Folder tidak bisa dibagikan. Pilih file di dalamnya."))
    }

    @Test // FR-04
    fun `a long press starts selecting, dragging takes a range and back again`() {
        repeat(6) { file("Deret/$it.txt", "x") }
        open("Deret")
        waitFor(hasText("5.txt"))
        compose.onNodeWithText("1.txt").performTouchInput { longClick() }
        waitFor(hasText("1 dipilih")) // the release is not also a tap that would undo it
        back()
        compose.waitForIdle()
        val list = compose.onNodeWithTag("files")
        val offset = list.fetchSemanticsNode().boundsInRoot.topLeft
        fun centre(name: String) = compose.onNodeWithText(name).fetchSemanticsNode().boundsInRoot.center - offset
        val (first, fourth, second) = listOf(centre("0.txt"), centre("3.txt"), centre("1.txt"))
        list.performTouchInput { down(first); advanceEventTime(1_000); move(); moveTo(fourth) }
        waitFor(hasText("4 dipilih"))
        list.performTouchInput { moveTo(second) }
        waitFor(hasText("2 dipilih"))
        list.performTouchInput { up() }
        compose.waitForIdle()
        compose.onNodeWithText("2 dipilih").assertIsDisplayed()
        compose.onNodeWithText("5.txt").performTouchInput { click() }
        waitFor(hasText("3 dipilih"))
    }

    @Test // AC-04-5
    fun `a running copy keeps a foreground service with a cancel button`() {
        val container = (RuntimeEnvironment.getApplication() as RakApp).container
        val spec = id.rak.app.data.files.OperationSpec(id.rak.app.data.files.OperationKind.Copy, 3, "/x", "Dokumen")
        compose.runOnUiThread { container.operations.submit(spec) { _, _, _ -> kotlinx.coroutines.awaitCancellation() } }
        val started = shadowOf(RuntimeEnvironment.getApplication()).nextStartedService
        val service = org.robolectric.Robolectric.buildService(id.rak.app.data.files.OperationService::class.java, started).create().startCommand(0, 1)
        val notification = shadowOf(service.get()).lastForegroundNotification
        assertEquals("Menyalin 3 file ke Dokumen", notification.extras.getString("android.title"))
        assertEquals("Batalkan", notification.actions.single().title)
        val cancel = shadowOf(notification.actions.single().actionIntent).savedIntent
        compose.runOnUiThread { service.get().onStartCommand(cancel, 0, 2) }
        waitFor(hasText("Dibatalkan. File yang sudah selesai tetap ada."))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        waitUntil { shadowOf(service.get()).isStoppedBySelf }
        assertEquals(0, compose.activity.getSystemService(NotificationManager::class.java).activeNotifications.size)
    }

    @Test
    fun `a slow copy can go on in the background and comes back on tap`() {
        val container = (RuntimeEnvironment.getApplication() as RakApp).container
        val spec = id.rak.app.data.files.OperationSpec(id.rak.app.data.files.OperationKind.Move, 3, "/x", "Dokumen")
        compose.runOnUiThread { container.operations.submit(spec) { _, _, _ -> kotlinx.coroutines.awaitCancellation() } }
        waitFor(hasText("Lanjut di latar belakang"))
        compose.onNodeWithText("Lanjut di latar belakang").performClick()
        compose.waitUntil(8_000) { compose.onAllNodesWithText("Lanjut di latar belakang").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Memindahkan 3 file ke Dokumen").performClick()
        waitFor(hasText("Lanjut di latar belakang"))
        compose.onNodeWithText("Lanjut di latar belakang").performClick()
        waitFor(hasContentDescription("Batalkan"))
        compose.onNodeWithContentDescription("Batalkan").performClick()
        waitFor(hasText("Dibatalkan. File yang sudah selesai tetap ada."))
    }

    @Test // PRD §2
    fun `choosing one more file only builds its own row again`() {
        repeat(12) { file("Banyak/isi $it.txt", "a") }
        open("Banyak")
        waitFor(hasText("isi 0.txt"))
        select("isi 0.txt")
        compose.waitForIdle()
        val choosing = composedDuring { compose.onNodeWithText("isi 3.txt").performClick(); compose.waitForIdle() }
        assertEquals("$choosing", 1, choosing["components.FileRow"])
        // What the bars at the bottom say, ten times a second while files are copied, is none of the list's business.
        val telling = composedDuring { compose.runOnUiThread { ViewModelProvider(compose.activity)[FileActionsViewModel::class.java].notify(UiText(R.string.share_failed)) }; waitFor(hasText("Belum bisa dibagikan dari lokasi ini.")) }
        assertTrue("$telling", "shell.Messages" in telling && "shell.Folder" !in telling && "components.FileRow" !in telling)
    }
}
