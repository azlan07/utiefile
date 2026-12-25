package id.rak.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import id.rak.app.MusicSamples
import id.rak.app.ui.components.Dock
import id.rak.app.ui.components.DockPlayer
import id.rak.app.ui.components.DockTab
import id.rak.app.data.music.parseLrc
import id.rak.app.ui.composedDuring
import id.rak.app.ui.theme.RakTheme
import id.rak.app.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp")
class PlayerGesturesTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private lateinit var sheet: PlayerSheet
    private val position = PlayerPosition()
    private var state by mutableStateOf(playerState(2))
    private var lyrics by mutableStateOf<LyricsState?>(null)
    private val heard = mutableListOf<String>()

    @Before
    fun show() {
        MusicSamples.withoutPictures()
        compose.setContent {
            RakTheme(ThemeMode.Light) {
                sheet = rememberPlayerSheet()
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    Dock(
                        DockTab.Music, {}, DockPlayer(state.current.title, state.samples, { position.shown }, true),
                        Modifier.onPlaced { sheet.dockTop = it.positionInRoot().y }, onOpenPlayer = sheet::open, playerModifier = Modifier.pullsUp(sheet),
                    )
                }
                PlayerOverlay(
                    state, sheet, position,
                    PlayerActions(
                        next = { heard += "next"; state = state.copy(index = state.index + 1) }, previousSong = { heard += "previous"; state = state.copy(index = state.index - 1) },
                        previous = { heard += "button previous" }, seekTo = { heard += "seek %.1f".format(java.util.Locale.ROOT, it) }, seekToTime = { heard += "seek $it ms" }, openQueue = { heard += "queue" },
                    ),
                    lyrics,
                )
            }
        }
    }

    private fun title() = compose.onNodeWithText(state.current.title)
    /** Slow enough at the end not to count as a flick. */
    private fun TouchInjectionScope.pull(distance: Float) {
        down(center)
        repeat(20) { moveBy(Offset(0f, distance / 20), 16) }
        repeat(10) { move(16) }
        up()
    }
    private fun pullDock(part: Float) = compose.onNodeWithText(state.current.title).performTouchInput { pull(-sheet.dockTop * part) }

    @Test // P3-T04
    fun `let go below 0_4 it falls back into the dock`() {
        pullDock(0.35f)
        compose.waitForIdle()
        assertEquals(0f, sheet.progress)
        assertFalse(sheet.open)
        compose.onNodeWithTag("player").assertDoesNotExist()
    }

    @Test // P3-T04
    fun `let go above 0_4 it opens all the way`() {
        pullDock(0.5f)
        compose.waitForIdle()
        assertEquals(1f, sheet.progress)
        compose.onNodeWithTag("player").assertIsDisplayed()
    }

    @Test
    fun `it follows the finger one to one`() {
        val dock = title()
        dock.performTouchInput { down(center); moveBy(Offset(0f, -40f)); moveBy(Offset(0f, -sheet.dockTop * 0.1f)) }
        val before = sheet.progress
        compose.onNodeWithTag("player-title").assertExists()
        compose.onNodeWithTag("player").performTouchInput { moveBy(Offset(0f, -sheet.dockTop * 0.25f)) }
        assertEquals(0.25f, sheet.progress - before, 0.01f)
        compose.onNodeWithTag("player").performTouchInput { up() }
    }

    @Test
    fun `a short flick is enough in both directions`() {
        title().performTouchInput { swipe(center, center - Offset(0f, 120f), 60) }
        compose.waitForIdle()
        assertEquals(1f, sheet.progress)
        compose.onNodeWithTag("player").performTouchInput { swipe(center, center + Offset(0f, 200f), 60) }
        compose.waitForIdle()
        assertEquals(0f, sheet.progress)
    }

    private fun open() {
        compose.runOnIdle { sheet.open() }
        compose.waitForIdle()
    }

    @Test
    fun `back and the arrow close it`() {
        open()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(0f, sheet.progress)
        open()
        compose.onNodeWithContentDescription("Tutup pemutar").performClick()
        compose.waitForIdle()
        assertEquals(0f, sheet.progress)
    }

    @Test // AC-12-1
    fun `swiping the cover changes the song in both directions`() {
        open()
        compose.onNodeWithTag("player-cover").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(listOf("next"), heard)
        compose.onNodeWithTag("player-cover").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(listOf("next", "previous"), heard)
        assertTrue(sheet.open)
    }

    @Test
    fun `a small sideways movement keeps the song`() {
        open()
        compose.onNodeWithTag("player-cover").performTouchInput { down(center); repeat(10) { moveBy(Offset(-5f, 0f), 32) }; repeat(10) { move(16) }; up() }
        compose.waitForIdle()
        assertEquals(emptyList<String>(), heard)
    }

    @Test
    fun `the first song has nothing before it`() {
        state = playerState(0)
        open()
        compose.onNodeWithTag("player-cover").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(emptyList<String>(), heard)
    }

    @Test // AC-12-3
    fun `the flat bar of a song that is not measured yet can be moved, and seeks once`() {
        state = state.copy(samples = FloatArray(0))
        open()
        compose.onNodeWithContentDescription("Posisi lagu").performTouchInput { swipe(centerLeft, center + Offset(width * 0.3f, 0f), 300) }
        compose.waitForIdle()
        assertEquals(listOf("seek 0.8"), heard)
        assertEquals(0.8f, position.shown, 0.01f)
        assertTrue(sheet.open)
    }

    @Test
    fun `the backs of the next songs lead to the queue, and every button works`() {
        open()
        compose.onNodeWithContentDescription("Buka antrean").performClick()
        compose.onNodeWithContentDescription("Lagu sebelumnya").performClick()
        compose.onNodeWithTag("player-cover").fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions)!!.let { actions ->
            assertEquals(listOf("Lagu berikutnya", "Lagu sebelumnya"), actions.map { it.label })
        }
        assertEquals(listOf("queue", "button previous"), heard)
    }

    @Test
    fun `covers never overlap or jump while they change places`() {
        val steps = (-100..400).map { it / 100f }
        for ((a, b) in steps.zipWithNext()) {
            val (left, width) = coverPlace(a, 296f)
            val (next, nextWidth) = coverPlace(b, 296f)
            assertTrue("jump at $a", abs(next - left) < 5f && abs(nextWidth - width) < 5f)
        }
        for (slot in steps.filter { it <= 3f }) {
            val (left, width) = coverPlace(slot, 296f)
            assertTrue("overlap at $slot", left + width <= coverPlace(slot + 1f, 296f).first)
        }
    }

    /** The wave, the time and the moving sheet are drawn, not built: only that keeps every frame short. */
    @Test // PRD §2
    fun `time that passes and a sheet that is pulled do not build the screens again`() {
        fun tenSeconds() = composedDuring { repeat(10) { compose.runOnUiThread { position.played += 0.01f }; compose.waitForIdle() } }
        assertEquals("in the dock", emptySet<String>(), tenSeconds().keys)
        pullDock(0.5f)
        compose.waitForIdle()
        assertEquals("in the open player", setOf("player.Elapsed"), tenSeconds().keys)
        val pulled = composedDuring {
            compose.onNodeWithTag("player").performTouchInput { down(center); repeat(20) { moveBy(Offset(0f, 8f), 16) } }
            compose.waitForIdle()
        }
        assertTrue("${sheet.progress}", sheet.progress in 0.5f..0.95f)
        assertEquals("pulled", emptySet<String>(), pulled.keys)
    }

    @Test // FR-15
    fun `a line of the lyrics is played from its own time, also before the length of the song is known`() {
        lyrics = LyricsState.Ready(parseLrc("[00:00.00]baris satu\n[01:30.50]baris dua")!!)
        pullDock(0.5f)
        for (length in listOf(0L, 60_000L, 7_200_000L)) {
            state = state.copy(durationMs = length)
            compose.onNodeWithText("baris dua").performClick()
        }
        compose.waitForIdle()
        assertEquals(List(3) { "seek 90500 ms" }, heard)
    }
}
