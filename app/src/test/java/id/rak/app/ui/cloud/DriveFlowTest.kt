package id.rak.app.ui.cloud

import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import id.rak.app.MainActivity
import id.rak.app.data.cloud.TransferJob
import id.rak.app.data.cloud.drive.Grant
import id.rak.app.data.cloud.drive.SignInTrouble
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadow.api.Shadow
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Google Drive from finger to server. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class DriveFlowTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val fx = CloudFixture {
        file("Dokumen/tiket.pdf", "tiket")
        val folder = drive.folder("Kuliah")
        drive.add("tugas.txt", parent = folder.id, content = "bab satu")
        drive.add("anggaran.txt", content = "angka")
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(fx).around(compose)

    private fun connect() {
        compose.press("Google Drive")
        compose.tap("Masuk dengan Google")
        compose.tap("Buka Google Drive")
        compose.wait("Kuliah")
    }
    private fun title() = compose.onNodeWithTag("folder-title").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.single()?.text
    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test // AC-02-4, AC-18-1
    fun `from Beranda through signing in to a folder and back`() {
        compose.wait("Hubungkan")
        connect()
        assertEquals("Google Drive", title())
        compose.tap("Kuliah")
        compose.wait("tugas.txt")
        assertEquals("Kuliah", title())
        back()
        assertEquals("Google Drive", title())
        back()
        compose.wait("Terhubung")
    }

    @Test
    fun `a refusal says what to do about it`() {
        fx.google.grant = { Grant.Refused(SignInTrouble.NotSetUp) }
        compose.press("Google Drive")
        compose.tap("Masuk dengan Google")
        compose.wait("Google belum mengenal utiefile.", part = true)
        fx.google.grant = { Grant.Refused(SignInTrouble.Unknown, "8, 28000") }
        compose.tap("Masuk dengan Google")
        compose.wait("Google menolak dengan kode 8, 28000.", part = true)
        compose.tap("Buka panduan")
        assertEquals("https://github.com/azlan07/utiefile/blob/main/docs/SETUP-DRIVE.md", shadowOf(compose.activity).nextStartedActivity.dataString)
        shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true) // a phone without a browser
        compose.tap("Buka panduan")
        compose.wait("Tidak ada browser di HP ini.", part = true)
    }

    @Test
    fun `a file of the phone is pasted into Drive`() {
        connect()
        compose.onNodeWithTag("tab-Files").performClick()
        compose.tap("Dokumen")
        compose.hold("tiket.pdf")
        compose.tap("Salin")
        back(); back()
        compose.press("Google Drive")
        compose.tap("Unggah ke sini")
        compose.until { fx.drive.named("tiket.pdf").size == 1 }
        compose.wait("tiket.pdf")
        assertEquals("tiket", fx.text("Dokumen/tiket.pdf"))
        compose.wait("1 file diunggah ke Google Drive")
    }

    @Test
    fun `files for Drive are picked on the phone`() {
        connect()
        compose.tap("Kuliah")
        compose.tapIcon("Buat folder atau unggah")
        compose.tap("Unggah dari HP")
        compose.wait("Pilih file")
        compose.tap("Dokumen")
        compose.tap("tiket.pdf")
        compose.wait("Ke Kuliah")
        compose.tap("Unggah")
        compose.until { fx.drive.named("tiket.pdf").isNotEmpty() }
        assertEquals(fx.drive.named("Kuliah").single().id, fx.drive.named("tiket.pdf").single().parent)
        compose.wait("tugas.txt")
        assertEquals("Kuliah", title()) // back where it began
    }

    @Test
    fun `a file of Drive is downloaded, by itself and into a chosen folder`() {
        connect()
        compose.hold("anggaran.txt")
        compose.tap("Unduh")
        compose.until { fx.text("Download/anggaran.txt") == "angka" }
        compose.hold("Kuliah")
        compose.tap("Salin")
        compose.tap("Dokumen")
        compose.tap("Unduh ke sini")
        compose.until { fx.text("Dokumen/Kuliah/tugas.txt") == "bab satu" }
    }

    @Test
    fun `to Drive's bin and out again`() {
        connect()
        compose.hold("anggaran.txt")
        compose.tap("Hapus")
        compose.waitGone(hasText("anggaran.txt"))
        assertTrue(fx.drive.items.values.single { it.name == "anggaran.txt" }.trashed)
        compose.tap("Urungkan")
        compose.wait("anggaran.txt")
        compose.until { fx.drive.named("anggaran.txt").size == 1 }
    }

    @Test // PRD §7.6
    fun `an upload without internet waits, says so, and asks Android to wake utiefile`() {
        connect()
        fx.networks.become(online = false, wifi = false)
        compose.tapIcon("Buat folder atau unggah")
        compose.tap("Unggah dari HP")
        compose.tap("Dokumen")
        compose.tap("tiket.pdf")
        compose.tap("Unggah")
        compose.wait("Mengunggah 1 item ke Google Drive")
        compose.wait("Menunggu internet")
        val job = fx.app.getSystemService(JobScheduler::class.java).allPendingJobs.single { it.service.className.endsWith("TransferJob") }
        assertTrue(job.requiredNetwork != null)
        val service = Robolectric.buildService(TransferJob::class.java).create()
        val parameters = Shadow.newInstanceOf(JobParameters::class.java)
        assertTrue(service.get().onStartJob(parameters))
        fx.networks.become()
        compose.until { fx.drive.named("tiket.pdf").size == 1 }
        compose.until { shadowOf(service.get()).isJobFinished }
        service.destroy()
    }

    @Test
    fun `a new name`() {
        connect()
        compose.hold("anggaran.txt")
        compose.tap("Lainnya")
        compose.tap("Ganti nama")
        compose.onNodeWithTag("name-field").performTextReplacement("rencana.txt")
        compose.onNodeWithTag("name-field").performImeAction()
        compose.until { fx.drive.named("rencana.txt").size == 1 }
        compose.wait("rencana.txt")
    }

    @Test // AC-18-3
    fun `without internet a folder that was seen stays, another one says why it is empty`() {
        connect()
        fx.drive.folder("Baru")
        compose.tapIcon("Menu folder")
        compose.tap("Muat ulang")
        compose.wait("Baru")
        fx.drive.server.dead = true
        compose.tapIcon("Menu folder")
        compose.tap("Muat ulang")
        compose.wait(hasText("Terakhir diperbarui", substring = true))
        compose.wait("anggaran.txt")
        compose.tap("Baru")
        compose.wait("Drive belum bisa dibuka")
        fx.drive.server.dead = false
        compose.tap("Coba lagi")
        compose.wait("Folder ini masih kosong")
    }

    @Test // AC-18-5
    fun `when Google wants to see the owner again, the list stays`() {
        connect()
        fx.drive.token = "t2"
        fx.google.grant = { Grant.Refused(SignInTrouble.Unknown) }
        compose.tapIcon("Menu folder")
        compose.tap("Muat ulang")
        compose.wait("Google minta kamu masuk lagi.")
        compose.wait("anggaran.txt")
        fx.google.grant = { Grant.Token("t2") }
        compose.tap("Masuk lagi")
        compose.waitGone(hasText("Google minta kamu masuk lagi."))
    }

    @Test
    fun `searching in Drive finds what lies deeper`() {
        connect()
        compose.tapIcon("Cari di Google Drive")
        compose.onNodeWithTag("search-field").performTextReplacement("tugas")
        compose.wait("tugas.txt")
        compose.onNodeWithTag("search-field").performTextReplacement("tidak ada")
        compose.wait("Tidak ada nama seperti itu di Drive.")
    }

    @Test
    fun `a document is fetched and shown by another app`() {
        connect()
        shadowOf(compose.activity).nextStartedActivity
        compose.tap("anggaran.txt")
        var started: Intent? = null
        compose.until { shadowOf(compose.activity).nextStartedActivity?.also { started = it } != null }
        assertEquals(Intent.ACTION_VIEW, started?.action)
        assertEquals("text/plain", started?.type)
        assertEquals("angka", compose.activity.contentResolver.openInputStream(started!!.data!!)!!.use { it.readBytes().decodeToString() })
    }

    @Test // AC-18-4
    fun `disconnecting forgets everything`() {
        connect()
        back(); back()
        compose.tapIcon("Pengaturan")
        compose.press("Google Drive")
        compose.tap("Putuskan Google Drive")
        compose.tap("Putuskan")
        compose.wait("Masuk dengan Google")
        assertEquals("a@b.c", fx.google.revoked)
    }
}
