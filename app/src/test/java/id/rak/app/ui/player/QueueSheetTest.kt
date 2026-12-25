package id.rak.app.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import id.rak.app.MusicSamples
import id.rak.app.ui.theme.RakTheme
import id.rak.app.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp")
class QueueSheetTest {
    @get:Rule val compose = createComposeRule()

    private var state by mutableStateOf(playerState(1))
    private val titles get() = state.queue.map { it.title }
    private var played = -1

    @Before
    fun show() {
        MusicSamples.withoutPictures()
        compose.setContent {
            RakTheme(ThemeMode.Light) {
                QueueSheet(
                    state, onPlay = { played = it },
                    onMove = { from, to -> state = state.copy(queue = state.queue.toMutableList().apply { add(to, removeAt(from)) }) },
                    onRemove = { id -> state = state.copy(queue = state.queue.filterNot { it.id == id }) }, onDismiss = {},
                )
            }
        }
        compose.waitForIdle()
    }

    private fun drag(title: String, rows: Float) {
        val height = compose.onNodeWithTag("handle-$title", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.height * 66f / 48f
        compose.onNodeWithTag("handle-$title", useUnmergedTree = true).performTouchInput {
            down(center)
            moveBy(Offset(0f, if (rows > 0) viewConfiguration.touchSlop + 1 else -viewConfiguration.touchSlop - 1))
            repeat(20) { moveBy(Offset(0f, height * rows / 20), 16) }
            up()
        }
        compose.waitForIdle()
    }

    @Test // AC-12-2
    fun `dragging the handle moves a song down and up`() {
        drag("Stasiun Terakhir", 2f)
        assertEquals(listOf("Ombak Kecil", "Kaset Biru", "Stasiun Terakhir", "Teras Depan"), titles.take(4))
        drag("Teras Depan", -3f)
        assertEquals(listOf("Teras Depan", "Ombak Kecil", "Kaset Biru", "Stasiun Terakhir"), titles.take(4))
    }

    @Test // AC-12-2
    fun `swiping takes a song out`() {
        compose.onNodeWithText("Kaset Biru").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(6, titles.size)
        assertEquals(false, "Kaset Biru" in titles)
    }

    @Test
    fun `the same is possible without gestures`() {
        val node = compose.onNodeWithText("Kaset Biru").fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions)!!
        compose.runOnUiThread { node.first { it.label == "Pindahkan ke atas" }.action() }
        compose.waitForIdle()
        assertEquals(listOf("Stasiun Terakhir", "Kaset Biru"), titles.take(2))
    }

    @Test
    fun `tapping plays that song`() {
        compose.onNodeWithText("Teras Depan").performClick()
        assertEquals(3, played)
    }
}
