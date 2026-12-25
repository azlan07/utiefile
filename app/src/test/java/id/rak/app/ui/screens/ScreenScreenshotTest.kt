package id.rak.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import id.rak.app.data.prefs.Settings
import id.rak.app.data.storage.Space
import id.rak.app.ui.components.Dock
import id.rak.app.ui.components.DockTab
import id.rak.app.ui.files.FilesScreen
import id.rak.app.ui.home.HomeContent
import id.rak.app.ui.home.HomeUiState
import id.rak.app.ui.music.MusicScreen
import id.rak.app.ui.permission.PermissionScreen
import id.rak.app.ui.settings.SettingsContent
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakTheme
import id.rak.app.ui.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every screen in light, dark and at 200% text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-320dpi")
class ScreenScreenshotTest(private val look: String) {
    @get:Rule val compose = createComposeRule()

    private val space = Space(total = 128_000_000_000, free = 43_800_000_000)

    private fun capture(name: String, tab: DockTab? = null, screen: @Composable () -> Unit) {
        if (look == "font200") RuntimeEnvironment.setFontScale(2f)
        compose.setContent {
            RakTheme(if (look == "dark") ThemeMode.Dark else ThemeMode.Light) {
                Column(Modifier.fillMaxSize().background(LocalRakColors.current.ground)) {
                    Box(Modifier.weight(1f)) { screen() }
                    if (tab != null) Dock(tab, {}, player = null)
                }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/${name}_$look.png")
    }

    @Test fun permission() = capture("permission") { PermissionScreen(blocked = false, {}, {}) }

    @Test fun permissionBlocked() = capture("permission_blocked") { PermissionScreen(blocked = true, {}, {}) }

    @Test fun home() = capture("home", DockTab.Home) { HomeContent(HomeUiState.Ready(space), {}) }

    @Test fun homeUnreadable() = capture("home_unreadable", DockTab.Home) { HomeContent(HomeUiState.Unreadable, {}) }

    @Test fun filesWithoutAccess() = capture("files_no_access", DockTab.Files) { FilesScreen(hasAccess = false, blocked = false, {}) }

    @Test fun files() = capture("files", DockTab.Files) { FilesScreen(hasAccess = true, blocked = false, {}) }

    @Test fun musicWithoutAccess() = capture("music_no_access", DockTab.Music) { MusicScreen(hasAccess = false, blocked = false, {}) }

    @Test fun music() = capture("music", DockTab.Music) { MusicScreen(hasAccess = true, blocked = false, {}) }

    @Test fun settings() = capture("settings") {
        SettingsContent(Settings(if (look == "dark") ThemeMode.Dark else ThemeMode.Light, pureBlack = false, onboarded = true), {}, {}, {})
    }

    @Test fun settingsNotSaved() = capture("settings_not_saved") {
        SettingsContent(Settings(), {}, {}, {}, notSaved = true)
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = listOf("light", "dark", "font200")
    }
}
