package id.rak.app.ui.files

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.FolderView
import id.rak.app.ui.theme.RakTheme
import id.rak.app.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** How the list of a folder behaves under the finger, and when its files change. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class FolderScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun file(name: String) = FileEntry("/s/0/Download/$name", name, false, 1_000, 0)
    private var state by mutableStateOf(ready(List(40) { file("berkas %02d.txt".format(it)) }))
    private fun ready(files: List<FileEntry>, grid: Boolean = false) =
        FilesUiState(listOf(Crumb("/s/0", "Internal"), Crumb("/s/0/Download", "Download")), emptyList(), FolderView(grid = grid), content = FolderContent.Ready(files))

    private fun show() = compose.setContent { RakTheme(ThemeMode.Light) { FolderScreen(state, emptyMap(), picking = false, FolderActions(back = {})) } }
    private fun add(name: String) { state = state.copy(content = FolderContent.Ready(listOf(file(name)) + (state.content as FolderContent.Ready).entries)); compose.waitForIdle() }
    private fun titleHeight() = compose.onAllNodesWithTag("folder-title", useUnmergedTree = true).fetchSemanticsNodes().singleOrNull()?.boundsInRoot?.height ?: 0f

    @Test // AC-03-5
    fun `a new file that sorts first is seen at once`() {
        show()
        add("aaa baru.txt")
        compose.onNodeWithText("aaa baru.txt").assertIsDisplayed()
        state = state.copy(view = FolderView(grid = true))
        compose.waitForIdle()
        add("aaa 2.txt")
        compose.onNodeWithText("aaa 2.txt").assertIsDisplayed()
    }

    @Test // AC-03-5
    fun `whoever reads further down is not thrown back to the top`() {
        show()
        compose.onNodeWithTag("files").performScrollToIndex(20)
        add("aaa baru.txt")
        compose.onNodeWithText("berkas 20.txt").assertIsDisplayed()
        compose.onNodeWithText("aaa baru.txt").assertDoesNotExist()
    }

    @Test // AC-03-6
    fun `the large title makes room on the way down and comes back at the top`() {
        show()
        val whole = titleHeight()
        val create = "Buat folder atau file"
        compose.onNodeWithContentDescription(create).assertIsDisplayed()
        compose.onNodeWithTag("files").performTouchInput { swipeUp(durationMillis = 400) }
        compose.waitForIdle()
        assertEquals(0f, titleHeight(), 1f)
        assertEquals("the small one took its place", 2, compose.onAllNodesWithText("Download").fetchSemanticsNodes().size) // and the path
        compose.onNodeWithContentDescription(create).assertDoesNotExist()
        repeat(3) { compose.onNodeWithTag("files").performTouchInput { swipeDown(durationMillis = 200) } }
        compose.waitForIdle()
        assertEquals(whole, titleHeight(), 1f)
        compose.onNodeWithText("berkas 00.txt").assertIsDisplayed()
        compose.onNodeWithContentDescription(create).assertIsDisplayed()
    }

    @Test
    fun `a title that is away comes back when the folder has become short`() {
        show()
        compose.onNodeWithTag("files").performTouchInput { swipeUp(durationMillis = 400) }
        compose.waitForIdle()
        assertTrue(titleHeight() < 1f)
        state = ready(listOf(file("sisa.txt")))
        compose.waitForIdle()
        assertTrue(titleHeight() > 20f)
    }
}
