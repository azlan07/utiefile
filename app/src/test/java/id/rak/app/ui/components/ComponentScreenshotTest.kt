package id.rak.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import id.rak.app.core.FileKind
import id.rak.app.ui.screens.assertAccessible
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakTheme
import id.rak.app.ui.theme.ThemeMode
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h960dp-320dpi")
class ComponentScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val samples = FloatArray(200) { abs(sin(it * 0.37f) * sin(it * 0.05f)) * 0.9f + 0.05f }
    private val shelf = listOf(
        ShelfItem(FileKind.Photo, "Foto", "31,4 GB", 314), ShelfItem(FileKind.Video, "Video", "24,8 GB", 248),
        ShelfItem(FileKind.App, "Aplikasi", "12,7 GB", 127), ShelfItem(FileKind.Audio, "Musik", "9,6 GB", 96),
        ShelfItem(FileKind.Other, "Lainnya", "3,6 GB", 36), ShelfItem(FileKind.Document, "Dokumen", "2,1 GB", 21),
    )

    @Composable
    private fun Components() {
        Column(
            Modifier.testTag("all").background(LocalRakColors.current.ground).fillMaxWidth().padding(top = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                StorageShelf(shelf, onOpen = {})
                SegmentRow(listOf("Lagu", "Album", "Artis", "Folder", "Playlist"), 0, {})
                Waveform(samples, { 0.38f }, Modifier.fillMaxWidth(), onSeek = {}, description = "Posisi lagu")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { PlayButton(true, {}); PlayButton(false, {}) }
            }
            EmptyState("Belum ada lagu", "Salin file musik ke HP ini, lalu buka lagi tab Musik.", action = "Beri izin musik")
            Dock(DockTab.Music, {}, DockPlayer("Stasiun Terakhir", samples, { 0.38f }, playing = true))
            Dock(DockTab.Home, {}, player = null)
        }
    }

    private fun capture(mode: ThemeMode, name: String) {
        compose.setContent { RakTheme(mode) { Components() } }
        compose.assertAccessible(name)
        compose.onNodeWithTag("all").captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun light() = capture(ThemeMode.Light, "components_light")

    @Test fun dark() = capture(ThemeMode.Dark, "components_dark")

    @Test
    @Config(qualifiers = "w360dp-h1600dp-320dpi", fontScale = 2f)
    fun `light at 200 percent text`() = capture(ThemeMode.Light, "components_font200")

    @Test
    @OptIn(ExperimentalRoborazziApi::class)
    fun sheet() {
        compose.setContent {
            RakTheme(ThemeMode.Light) {
                Components()
                RakSheet("Menyalin 3 file ke Dokumen", onDismiss = {}) { Text("7,7 dari 12,4 MB", Modifier.padding(top = 16.dp)) }
            }
        }
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/sheet_light.png")
    }
}
