package id.rak.app.ui.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import id.rak.app.MainActivity
import id.rak.app.ui.cloud.CloudFixture
import id.rak.app.ui.cloud.press
import id.rak.app.ui.cloud.wait
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Home sums up what utiefile does, and every part of it leads there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp")
class HomeFlowTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val fx = CloudFixture {
        file("Dokumen/tiket.pdf", "satu"); file("Download/Brosur.PDF", "dua"); file("Download/catatan.txt", "bukan")
        file(".cache/rahasia.pdf", "tersembunyi")
        for (i in 1..7) file("Buka/arsip$i.pdf", "isi")
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(fx).around(compose)

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test // AC-02-5
    fun `the PDF card counts what its list shows`() {
        compose.wait("9 file")
        compose.press("PDF")
        compose.wait("tiket.pdf"); compose.wait("Brosur.PDF")
        compose.onNodeWithText("catatan.txt").assertDoesNotExist()
        compose.onNodeWithText("rahasia.pdf").assertDoesNotExist()
        compose.wait(hasText("9 file, ", substring = true))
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

    @Test // AC-02-8
    fun `five files opened last, the others on request`() {
        for (i in 1..7) {
            compose.press("PDF")
            compose.press("arsip$i.pdf")
            compose.wait("Buka di aplikasi lain")
            back(); back()
            compose.wait("Terakhir dibuka")
        }
        compose.wait("arsip7.pdf"); compose.wait("arsip3.pdf")
        compose.onNodeWithText("arsip2.pdf").assertDoesNotExist()
        compose.press("Tampilkan 2 lainnya")
        compose.wait("arsip1.pdf")
        compose.press("Tampilkan lebih sedikit")
        compose.waitUntil(8_000) { compose.onAllNodes(hasText("arsip1.pdf")).fetchSemanticsNodes().isEmpty() }
    }
}
