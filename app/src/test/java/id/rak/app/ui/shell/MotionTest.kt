package id.rak.app.ui.shell

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import id.rak.app.MusicSamples
import id.rak.app.core.FileKind
import id.rak.app.data.cloud.immich.Shot
import id.rak.app.ui.components.ShelfItem
import id.rak.app.ui.components.StorageShelf
import id.rak.app.ui.immich.ImmichUiState
import id.rak.app.ui.immich.Month
import id.rak.app.ui.immich.ShotViewer
import id.rak.app.ui.player.PlayerActions
import id.rak.app.ui.player.PlayerOverlay
import id.rak.app.ui.player.PlayerPosition
import id.rak.app.ui.player.PlayerSheet
import id.rak.app.ui.player.playerState
import id.rak.app.ui.player.rememberPlayerSheet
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

/** The back gesture shows where it leads before it is finished, and can still be taken back. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp")
class BackGestureTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val dispatcher get() = compose.activity.onBackPressedDispatcher

    @Before fun noPictures() = MusicSamples.withoutPictures()

    private fun pullBack(progress: Float) {
        compose.runOnUiThread { dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 400f, 0f, BackEventCompat.EDGE_LEFT)) }
        compose.runOnUiThread { dispatcher.dispatchOnBackProgressed(BackEventCompat(60f, 400f, progress, BackEventCompat.EDGE_LEFT)) }
        compose.waitForIdle()
    }
    private fun letGo() { compose.runOnUiThread { dispatcher.onBackPressed() }; compose.waitForIdle() }
    private fun takeBack() { compose.runOnUiThread { dispatcher.dispatchOnBackCancelled() }; compose.waitForIdle() }

    @Test
    fun `the player gives way, comes back or closes`() {
        lateinit var sheet: PlayerSheet
        compose.setContent { RakTheme(ThemeMode.Light) { sheet = rememberPlayerSheet(); PlayerOverlay(playerState(), sheet, PlayerPosition(), PlayerActions()) } }
        compose.runOnIdle { sheet.dockTop = 700f; sheet.open() }
        compose.waitForIdle()
        pullBack(0.8f)
        assertTrue("${sheet.progress}", sheet.progress in 0.85f..0.95f)
        takeBack()
        assertEquals(1f, sheet.progress)
        pullBack(0.8f)
        letGo()
        assertEquals(0f, sheet.progress)
        assertFalse(sheet.open)
    }

    @Test
    fun `a photo gives way, comes back or closes`() {
        var closed = 0
        val state = ImmichUiState(listOf(Month("2025-12-01", 1, listOf(Shot("a", false, 1_766_000_000_000, null)))), viewing = 0)
        compose.setContent { RakTheme(ThemeMode.Light) { ShotViewer(state, {}, {}, { closed++ }, {}) { _, _, _ -> } } }
        fun width() = compose.onNodeWithTag("viewer").fetchSemanticsNode().boundsInRoot.width
        val whole = width()
        pullBack(0.8f)
        assertTrue("${width()} of $whole", width() < whole * 0.95f)
        takeBack()
        assertEquals(whole, width())
        assertEquals(0, closed)
        pullBack(0.8f)
        letGo()
        assertEquals(1, closed)
    }
}

/** The shelf fills once, and the page of a folder is there whole in the end. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp")
class ShelfRiseTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `the books come up from below and stay`() {
        compose.mainClock.autoAdvance = false
        compose.setContent { RakTheme(ThemeMode.Light) { StorageShelf(listOf(ShelfItem(FileKind.Photo, "Foto", "1 GB", 1), ShelfItem(FileKind.Audio, "Musik", "1 GB", 1)), rises = true, onOpen = {}) } }
        fun top() = compose.onNodeWithContentDescription("Foto, 1 GB").fetchSemanticsNode().positionInRoot.y
        repeat(4) { compose.mainClock.advanceTimeByFrame() }
        val early = top()
        compose.mainClock.advanceTimeBy(1_000)
        assertTrue("$early then ${top()}", early > top() + 40f)
    }
}

/** Who switched animations off in Android sees where something ends up, not how it gets there. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp")
class NoAnimationsTest {
    private object Off : MotionDurationScale { override val scaleFactor = 0f }
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>(effectContext = Off)

    @Before fun noPictures() = MusicSamples.withoutPictures()

    @Test
    fun `the player is there at once`() {
        lateinit var sheet: PlayerSheet
        compose.setContent { RakTheme(ThemeMode.Light) { sheet = rememberPlayerSheet(); PlayerOverlay(playerState(), sheet, PlayerPosition(), PlayerActions()) } }
        compose.runOnIdle { sheet.dockTop = 700f }
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { sheet.open() }
        repeat(2) { compose.mainClock.advanceTimeByFrame() }
        assertEquals(1f, sheet.progress)
        compose.runOnUiThread { sheet.close() }
        repeat(2) { compose.mainClock.advanceTimeByFrame() }
        assertEquals(0f, sheet.progress)
    }

    @Test
    fun `the shelf stands at once`() {
        compose.mainClock.autoAdvance = false
        compose.setContent { RakTheme(ThemeMode.Light) { StorageShelf(listOf(ShelfItem(FileKind.Photo, "Foto", "1 GB", 1), ShelfItem(FileKind.Audio, "Musik", "1 GB", 1)), rises = true, onOpen = {}) } }
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        val shelf = compose.onNodeWithContentDescription("Foto, 1 GB").fetchSemanticsNode()
        assertTrue("${shelf.positionInRoot}", shelf.positionInRoot.y < 20f)
    }
}
