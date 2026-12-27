package id.rak.app.ui.pdf

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeRight
import androidx.core.graphics.createBitmap
import id.rak.app.ui.theme.RakTheme
import id.rak.app.ui.theme.ThemeMode
import kotlinx.serialization.json.add
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp")
class PdfScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val asked = mutableListOf<Pair<Int, Int>>()

    private fun show(count: Int = 12, bad: Int = -1) = compose.setContent {
        RakTheme(ThemeMode.Light) {
            PdfScreen("Brosur.pdf", PdfState.Open(remember { mutableStateListOf<Float>().apply { repeat(count) { add(1.4f) } } }), { page, width -> asked += page to width; if (page == bad) null else createBitmap(10, 14) }, PdfActions())
        }
    }
    private fun page(number: Int, count: Int = 12) = compose.onNodeWithContentDescription("Halaman $number dari $count")
    private fun width(number: Int) = page(number).fetchSemanticsNode().size.width

    @Test
    fun `scrolling and jumping`() {
        show()
        compose.onNodeWithText("1 / 12").assertDoesNotExist() // read out in whole words instead
        page(1).assertIsDisplayed()
        compose.onNodeWithTag("pages").performScrollToIndex(4)
        page(5).assertIsDisplayed()
        compose.onNode(hasContentDescription("pindah halaman", substring = true)).performClick()
        compose.onNodeWithTag("page-field").performTextReplacement("13")
        compose.onNodeWithText("Pindah").performClick()
        compose.onNodeWithText("Tulis angka dari 1 sampai 12.").assertIsDisplayed()
        compose.onNodeWithTag("page-field").performTextReplacement("9")
        compose.onNodeWithText("Pindah").performClick()
        compose.waitForIdle()
        page(9).assertIsDisplayed()
        compose.onNodeWithTag("page-field").assertDoesNotExist()
    }

    @Test
    fun `two fingers enlarge, a double tap does and undoes it`() {
        show()
        val whole = width(1)
        compose.onNodeWithTag("pages").performTouchInput { pinch(center - Offset(40f, 0f), center - Offset(120f, 0f), center + Offset(40f, 0f), center + Offset(120f, 0f)) }
        compose.waitForIdle()
        assertTrue("${width(1)} of $whole", width(1) > whole * 2)
        compose.onNodeWithTag("pages").performTouchInput { doubleClick() }
        compose.waitForIdle()
        assertEquals(whole, width(1))
        compose.onNodeWithTag("pages").performTouchInput { doubleClick() }
        compose.waitForIdle()
        assertTrue(width(1) > whole * 2)
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertTrue("drawn again to be sharp: $asked", asked.any { (_, width) -> width == asked.first().second * 3 })
        val left = page(1).fetchSemanticsNode().positionInRoot.x
        compose.onNodeWithTag("pages").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertTrue(page(1).fetchSemanticsNode().positionInRoot.x > left)
    }

    @Test
    fun `a damaged page does not stop the others`() {
        show(count = 2, bad = 0)
        compose.onNodeWithText("Halaman ini tidak bisa ditampilkan.").assertIsDisplayed()
        page(2, 2).assertExists()
    }

    @Test
    fun `the password goes out once and is asked for again when wrong`() {
        val tried = mutableListOf<String>()
        var state by mutableStateOf(PdfState.Locked(canTry = true))
        compose.setContent { RakTheme(ThemeMode.Light) { PdfScreen("a.pdf", state, { _, _ -> null }, PdfActions(unlock = { tried += it })) } }
        compose.onNode(hasSetTextAction()).performTextInput("rahasia")
        compose.onNodeWithText("Buka").performClick()
        assertEquals(listOf("rahasia"), tried)
        state = state.copy(wrong = true)
        compose.onNodeWithText("Kata sandinya salah.").assertIsDisplayed()
    }
}
