package id.rak.app.ui.screens

import androidx.compose.ui.test.junit4.v2.createComposeRule
import id.rak.app.data.files.FileEntry
import id.rak.app.data.share.ShareTraffic
import id.rak.app.playback.sound.Preset
import id.rak.app.playback.sound.SoundSettings
import id.rak.app.ui.share.ShareScreen
import id.rak.app.ui.share.ShareUiState
import id.rak.app.ui.sound.SoundScreen
import id.rak.app.ui.sound.SoundSheet
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What phase 7 added, in light, dark and at 200% text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-320dpi")
class ExtrasScreenshotTest(private val look: String) {
    @get:Rule val compose = createComposeRule()

    @Test fun sound() = compose.capture(look, "sound") { SoundScreen(SoundSettings(true, Preset.Rock.gains, even = true), {}, {}) }

    @Test fun soundOff() = compose.capture(look, "sound_off") { SoundScreen(SoundSettings(), {}, {}) }

    @Test @Config(qualifiers = "w320dp-h640dp-320dpi") fun soundNarrow() = compose.capture(look, "sound_narrow") { SoundScreen(SoundSettings(true, listOf(12, -12, 3, 0, -4)), {}, {}) }

    @Test fun soundSheet() = compose.capture(look, "sound_sheet", window = true) { SoundSheet(SoundSettings(true, Preset.Bass.gains), {}, {}) }

    private val files = listOf(FileEntry("/s/0/Film/Liburan ke Bromo.mp4", "Liburan ke Bromo.mp4", false, 812_000_000, TODAY))
    private val url = "http://192.168.1.24:8090/k7mfw2xqpr/"

    @Test fun share() = compose.capture(look, "share") { ShareScreen(ShareUiState(files, listOf(url)), {}) }

    @Test fun shareRunning() = compose.capture(look, "share_running") { ShareScreen(ShareUiState(files + files, listOf(url, "http://10.0.0.7:8090/k7mfw2xqpr/"), ShareTraffic(2, 1, 1_240_000_000)), {}) }

    @Test fun shareNoWifi() = compose.capture(look, "share_no_wifi") { ShareScreen(ShareUiState(files, emptyList()), {}) }

    @Test fun shareNoPermission() = compose.capture(look, "share_no_permission") { ShareScreen(ShareUiState(files), {}, {}) }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = listOf("light", "dark", "font200")
    }
}
