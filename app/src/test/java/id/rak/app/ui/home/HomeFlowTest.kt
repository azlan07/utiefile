package id.rak.app.ui.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import id.rak.app.MainActivity
import id.rak.app.data.files.PathChange
import id.rak.app.ui.cloud.CloudFixture
import id.rak.app.ui.cloud.press
import id.rak.app.ui.cloud.tap
import id.rak.app.ui.cloud.tapIcon
import id.rak.app.ui.cloud.wait
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/** Home sums up what utiefile does, and every part of it leads there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp")
class HomeFlowTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val fx = CloudFixture {
        for (i in 1..7) file("Buka/arsip$i.pdf", "isi").setLastModified(1_600_000_000_000)
        for (i in 1..5) file("Kiriman/Baru/foto$i.pdf", "isi").setLastModified(1_700_000_000_000 + i * 86_400_000L)
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(fx).around(compose)

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test // AC-02-5
    fun `the vault is one tap away`() {
        compose.press("Terkunci")
        compose.wait("Buat kata sandi", part = true)
        back()
        compose.wait("Fitur utama")
    }

    @Test // AC-02-6
    fun `the equalizer card tells what is set`() {
        compose.wait("Mati")
        compose.press("Equalizer")
        compose.wait(hasTestTag("band-0"))
        compose.press("Bass")
        back()
        compose.wait("Equalizer")
        compose.wait("Bass")
        compose.onNodeWithText("Mati").assertDoesNotExist()
    }

    @Test
    fun `without songs there is no card for them`() {
        compose.wait("Fitur utama")
        compose.onNode(hasContentDescription("Acak semua")).assertDoesNotExist()
        compose.onNodeWithTag("tab-Home").assertIsDisplayed()
    }

    @Test // AC-02-10, AC-02-12
    fun `the four newest files lead to the folder they lie in`() {
        compose.wait("File terbaru")
        for (i in 2..5) compose.wait("foto$i.pdf")
        compose.onNodeWithText("foto1.pdf").assertDoesNotExist()
        compose.press("foto4.pdf")
        compose.wait("Baru") // the folder, with all that is in it
        compose.wait("foto1.pdf")
        compose.onNodeWithTag("tab-Files").assertIsSelected()
        assertNull("the file itself stays closed", shadowOf(compose.activity).nextStartedActivity)
    }

    private fun tab(name: String) { compose.onNodeWithTag("tab-$name").performClick(); compose.waitForIdle() }

    @Test // AC-02-13
    fun `from the folder of a new file the tab leads back to Beranda, every time`() {
        repeat(2) {
            compose.press("foto4.pdf"); compose.wait("foto1.pdf")
            tab("Home"); compose.wait("File terbaru")
        }
        compose.press("foto4.pdf"); compose.wait("foto1.pdf")
        compose.tapIcon("Kembali"); compose.wait("Memori internal")
        tab("Home"); compose.wait("File terbaru")
        tab("Files"); compose.wait("Memori internal")
        tab("Home"); compose.wait("File terbaru")
    }

    @Test // AC-02-13
    fun `the File tab stays at the place that was opened last, not at an older one`() {
        tab("Files"); compose.tap("Buka"); compose.wait("arsip1.pdf")
        tab("Home"); compose.press("foto4.pdf"); compose.wait("foto1.pdf")
        tab("Home"); compose.wait("File terbaru")
        tab("Files"); compose.wait("foto1.pdf")
        // A page of Beranda is still there after a visit to a folder.
        tab("Home"); compose.wait(hasContentDescription("Dokumen", substring = true))
        compose.onNode(hasContentDescription("Dokumen", substring = true)).performClick(); compose.wait("12 file, 36 B")
        tab("Music"); tab("Home"); compose.wait("12 file, 36 B")
    }

    @Test // AC-02-10
    fun `a new file shows up on its own`() {
        compose.wait("foto5.pdf")
        fx.file("Download/datang.pdf", "isi").setLastModified(1_700_900_000_000)
        runBlocking { fx.app.container.catalog.onPathsChanged(listOf(PathChange(null, fx.root.resolve("Download/datang.pdf").path))) }
        compose.wait("datang.pdf")
        compose.onNodeWithText("foto2.pdf").assertDoesNotExist()
    }

    @Test // AC-02-8
    fun `five files opened last, the others on request`() {
        compose.onNodeWithTag("tab-Files").performClick()
        compose.tap("Buka")
        for (i in 1..7) {
            compose.press("arsip$i.pdf")
            compose.waitUntil(8_000) { shadowOf(compose.activity).nextStartedActivity != null } // in another app
            ShadowSystemClock.advanceBy(Duration.ofSeconds(1)) // the clock of the test stands still, a person does not
        }
        compose.onNodeWithTag("tab-Home").performClick()
        compose.wait("Terakhir dibuka")
        compose.wait("arsip7.pdf"); compose.wait("arsip3.pdf")
        compose.onNodeWithText("arsip2.pdf").assertDoesNotExist()
        compose.press("Tampilkan 2 lainnya")
        compose.wait("arsip1.pdf")
        compose.press("Tampilkan lebih sedikit")
        compose.waitUntil(8_000) { compose.onAllNodes(hasText("arsip1.pdf")).fetchSemanticsNodes().isEmpty() }
    }
}
