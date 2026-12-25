package id.rak.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.core.FileKind
import id.rak.app.ui.theme.LightRak
import id.rak.app.ui.theme.RakTheme
import id.rak.app.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-320dpi")
class ComponentsTest {
    @get:Rule val compose = createComposeRule()

    /**
     * A radius r leaves the corner empty up to r * 0.29 along the diagonal: 8 dp for 28, 13 dp for 44.
     * So the point 10.5 dp in from both edges is filled only while playing.
     */
    @Test
    fun `play button is a rounded square while playing and a circle when paused`() {
        var playing by mutableStateOf(true)
        compose.setContent {
            RakTheme(ThemeMode.Light) {
                Box(Modifier.background(Color.White)) { PlayButton(playing, onClick = { playing = !playing }) }
            }
        }
        fun corner(label: String): Color {
            val pixels = compose.onNodeWithContentDescription(label).captureToImage().toPixelMap()
            val at = (10.5f * 2).toInt()
            return pixels[at, at]
        }
        assertEquals(LightRak.primary, corner("Jeda"))
        compose.onNodeWithContentDescription("Jeda").performClick()
        compose.waitForIdle()
        assertEquals(Color.White, corner("Putar"))
    }

    @Test
    fun `waveform is an adjustable slider for screen readers and touch`() {
        var progress by mutableFloatStateOf(0.25f)
        compose.setContent {
            RakTheme(ThemeMode.Light) {
                Waveform(FloatArray(57) { 0.5f }, { progress }, onSeek = { progress = it }, description = "Posisi lagu", modifier = Modifier.width(300.dp))
            }
        }
        val node = compose.onNodeWithContentDescription("Posisi lagu")
        node.assertRangeInfoEquals(ProgressBarRangeInfo(0.25f, 0f..1f))
        node.assertHeightIsAtLeast(48.dp)
        node.performSemanticsAction(SemanticsActions.SetProgress) { action -> check(action(0.6f)) }
        compose.runOnIdle { assertEquals(0.6f, progress, 0.001f) }
        node.performTouchInput { down(Offset(width * 0.5f, centerY)); up() }
        compose.runOnIdle { assertEquals(0.5f, progress, 0.02f) }
        node.performTouchInput { down(Offset(width * 0.5f, centerY)); moveTo(Offset(width * 0.7f, centerY)); moveTo(Offset(width * 0.9f, centerY)); up() }
        compose.runOnIdle { assertEquals(0.9f, progress, 0.02f) }
    }

    @Test
    fun `segments mark the active choice and report taps`() {
        var selected by mutableIntStateOf(0)
        compose.setContent {
            RakTheme(ThemeMode.Light) { SegmentRow(listOf("Lagu", "Album", "Artis"), selected, onSelect = { selected = it }) }
        }
        compose.onNodeWithText("Lagu").assertIsSelected()
        compose.onNodeWithText("Album").performClick()
        compose.onNodeWithText("Album").assertIsSelected()
        compose.onNodeWithText("Lagu").assertIsNotSelected()
        compose.onNodeWithText("Album").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `shelf reads out every spine with its size and opens the kind`() {
        var opened: FileKind? = null
        compose.setContent {
            RakTheme(ThemeMode.Light) {
                StorageShelf(listOf(ShelfItem(FileKind.Photo, "Foto", "31,4 GB", 31), ShelfItem(FileKind.Audio, "Musik", "9,6 GB", 10)), onOpen = { opened = it })
            }
        }
        compose.onNodeWithContentDescription("Foto, 31,4 GB").performClick()
        compose.runOnIdle { assertEquals(FileKind.Photo, opened) }
        compose.onNodeWithContentDescription("Musik, 9,6 GB").performClick()
        compose.runOnIdle { assertEquals(FileKind.Audio, opened) }
    }

    @Test
    fun `dock without a song shows only the tabs`() {
        var tab by mutableIntStateOf(0)
        compose.setContent {
            RakTheme(ThemeMode.Light) { Dock(DockTab.entries[tab], onTab = { tab = it.ordinal }, player = null) }
        }
        compose.onNodeWithText("Beranda").assertIsSelected()
        compose.onNodeWithText("Musik").performClick()
        compose.onNodeWithText("Musik").assertIsSelected()
        compose.onNodeWithContentDescription("Jeda").assertDoesNotExist()
        compose.onNodeWithContentDescription("Putar").assertDoesNotExist()
    }

    @Test
    fun `dock with a song controls it`() {
        val calls = mutableListOf<String>()
        compose.setContent {
            RakTheme(ThemeMode.Light) {
                Dock(
                    DockTab.Music, onTab = {},
                    player = DockPlayer("Stasiun Terakhir", FloatArray(38) { 0.5f }, { 0.3f }, playing = true),
                    onOpenPlayer = { calls += "open" }, onTogglePlay = { calls += "toggle" }, onNext = { calls += "next" },
                )
            }
        }
        compose.onNodeWithText("Stasiun Terakhir").performClick()
        compose.onNodeWithContentDescription("Jeda").performClick()
        compose.onNodeWithContentDescription("Lagu berikutnya").performClick()
        compose.runOnIdle { assertEquals(listOf("open", "toggle", "next"), calls) }
    }

    @Test
    fun `empty state offers its action only when there is one`() {
        var clicks = 0
        var action by mutableStateOf<String?>(null)
        compose.setContent {
            RakTheme(ThemeMode.Light) { EmptyState("Belum ada lagu", "Salin file musik ke HP ini.", action = action, onAction = { clicks++ }) }
        }
        compose.onNodeWithText("Belum ada lagu").assertExists()
        compose.onNodeWithText("Beri izin").assertDoesNotExist()
        action = "Beri izin"
        compose.onNodeWithText("Beri izin").performClick()
        compose.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun `sheet shows its title and closes on back`() {
        var open by mutableStateOf(true)
        compose.setContent {
            RakTheme(ThemeMode.Light) {
                Box(Modifier.size(390.dp, 844.dp)) { if (open) RakSheet("Menyalin 3 file", onDismiss = { open = false }) {} }
            }
        }
        compose.onNodeWithText("Menyalin 3 file").assertExists()
        androidx.test.espresso.Espresso.pressBack()
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(false, open) }
    }

    /** The label has the width its text needs and no parent clips it. */
    private fun assertNotCutOff(text: String) {
        val results = mutableListOf<TextLayoutResult>()
        val node = compose.onNodeWithText(text, useUnmergedTree = true)
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action -> check(action(results)) }
        val needed = results.single().multiParagraph.maxIntrinsicWidth
        val given = results.single().size.width
        assertTrue("\"$text\" needs $needed px but got $given", needed <= given + 1f)
        val label = node.fetchSemanticsNode()
        assertTrue("\"$text\" leaves the screen", label.boundsInRoot.right <= compose.onRoot().fetchSemanticsNode().size.width)
        assertTrue("\"$text\" is clipped", label.boundsInRoot.width >= label.size.width - 1f)
    }

    @Test
    fun `five music segments fit next to each other`() {
        val labels = listOf("Lagu", "Album", "Artis", "Folder", "Playlist")
        compose.setContent { RakTheme(ThemeMode.Light) { SegmentRow(labels, 0, {}, Modifier.width(342.dp)) } }
        labels.forEach(::assertNotCutOff)
        val last = compose.onNodeWithText("Playlist").fetchSemanticsNode().boundsInRoot
        assertEquals("the row fills its width", 342f * 2, last.right, 0.5f)
    }

    @Test
    @Config(qualifiers = "w360dp-h844dp-320dpi", fontScale = 2f)
    fun `dock labels stay complete at the largest text size`() {
        compose.setContent { RakTheme(ThemeMode.Light) { Dock(DockTab.Home, {}, player = null) } }
        listOf("Beranda", "File", "Musik").forEach(::assertNotCutOff)
    }

    @Test
    fun `every spine shows its whole name`() {
        val kinds = listOf(FileKind.Photo to "Foto", FileKind.Other to "Lainnya", FileKind.Document to "Dokumen", FileKind.App to "Aplikasi")
        compose.setContent {
            RakTheme(ThemeMode.Light) {
                StorageShelf(kinds.mapIndexed { i, (kind, name) -> ShelfItem(kind, name, "1,0 GB", 10L - i) }, Modifier.width(312.dp), onOpen = {})
            }
        }
        val ellipsised = kinds.map { it.second }.filter { name ->
            val results = mutableListOf<TextLayoutResult>()
            compose.onNodeWithTag("spine-$name", useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action -> check(action(results)) }
            results.single().isLineEllipsized(0)
        }
        assertEquals(emptyList<String>(), ellipsised)
    }

    @Test
    fun `large counts in messages read like everywhere else`() {
        compose.setContent { RakTheme(ThemeMode.Light) { Text(UiText(R.string.count_and_size, UiText(R.string.count_files, 1_204), "31,4 GB").text()) } }
        compose.onNodeWithText("1.204 file, 31,4 GB").assertExists()
    }
}
