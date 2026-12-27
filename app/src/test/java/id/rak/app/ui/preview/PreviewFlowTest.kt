package id.rak.app.ui.preview

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import id.rak.app.MainActivity
import id.rak.app.ui.cloud.CloudFixture
import id.rak.app.ui.cloud.tap
import id.rak.app.ui.cloud.tapIcon
import id.rak.app.ui.cloud.wait
import id.rak.app.ui.cloud.waitGone
import id.rak.app.ui.files.label
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Holding a picture, and opening a PDF, in the whole app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class PreviewFlowTest {
    private val phone = CloudFixture {
        for (name in listOf("bunga.jpg", "kucing.png", "laut.webp")) file("Gambar/$name", "x")
        file("Gambar/catatan.txt", "x")
        file("Gambar/rusak.pdf", "bukan pdf")
    }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(phone).around(compose)

    private val preview = hasTestTag("preview")
    private fun press(name: String) = compose.onNodeWithText(name).performTouchInput { longClick() }

    @Before
    fun open() {
        compose.wait(hasTestTag("tab-Files"))
        compose.onNodeWithTag("tab-Files").performClick()
        compose.tap("Gambar")
        compose.wait("bunga.jpg")
    }

    @Test
    fun `holding a picture shows it, a tap or back closes it`() {
        press("bunga.jpg")
        compose.wait(preview)
        compose.wait(hasContentDescription("Foto bunga.jpg"))
        compose.onNodeWithText("1 dipilih").assertDoesNotExist()
        compose.onNodeWithText("kucing.png").assertDoesNotExist() // what is covered is not read out
        compose.onNodeWithTag("preview").performTouchInput { click(center) }
        compose.waitGone(preview)
        press("kucing.png")
        compose.wait(preview)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitGone(preview)
        compose.wait("kucing.png") // still in the same folder
    }

    @Test
    fun `selecting starts from the preview, from the tile or from any other file`() {
        press("bunga.jpg")
        compose.wait(preview)
        compose.tap("Pilih")
        compose.waitGone(preview)
        compose.wait("1 dipilih")
        press("kucing.png") // while selecting, holding selects
        compose.wait("2 dipilih")
        compose.tapIcon("Batal memilih")
        press("catatan.txt")
        compose.wait("1 dipilih")
        compose.onNode(preview).assertDoesNotExist()
    }

    @Test
    fun `moving on after holding a picture selects nothing`() {
        compose.onNodeWithText("bunga.jpg").performTouchInput { down(center); advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100); moveBy(Offset(0f, 160f)); up() }
        compose.wait(preview)
        compose.onNodeWithTag("preview").performTouchInput { click(center) }
        compose.waitGone(preview)
        compose.onNode(hasText("dipilih", substring = true)).assertDoesNotExist()
    }

    @Test
    fun `without fingers both are still there`() {
        val row = compose.onNodeWithText("bunga.jpg").fetchSemanticsNode().config
        assertEquals("Lihat sekilas", row[SemanticsActions.OnLongClick].label)
        val select = row[SemanticsActions.CustomActions].single { it.label == "Pilih" }
        compose.runOnUiThread { select.action() }
        compose.wait("1 dipilih")
    }

    @Test
    fun `a picture that cannot be read says so`() {
        press("bunga.jpg")
        compose.wait(preview)
        compose.wait("tidak bisa ditampilkan", part = true)
    }

    @Test
    fun `a PDF opens inside the app`() {
        compose.tap("rusak.pdf")
        compose.wait("PDF ini tidak bisa dibuka")
        compose.onNodeWithTag("tab-Files").assertDoesNotExist()
        compose.tapIcon("Kembali")
        compose.wait("bunga.jpg")
    }
}
