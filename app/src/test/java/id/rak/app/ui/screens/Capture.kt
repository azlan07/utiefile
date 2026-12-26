package id.rak.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import id.rak.app.core.Formatters
import id.rak.app.ui.components.Dock
import id.rak.app.ui.components.DockTab
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakTheme
import id.rak.app.ui.theme.ThemeMode
import java.time.Instant
import org.robolectric.RuntimeEnvironment

/** The day on every picture, so that they are the same tomorrow. */
internal val TODAY = Instant.parse("2026-12-25T09:41:00Z").toEpochMilli()

/** One picture of [screen] in a [look]: light, dark or font200. [window] for sheets, which are windows of their own; [after] what is done first. */
internal fun ComposeContentTestRule.capture(
    look: String, name: String, tab: DockTab? = null, bar: (@Composable () -> Unit)? = null, window: Boolean = false, after: () -> Unit = {}, screen: @Composable () -> Unit,
) {
    if (look == "font200") RuntimeEnvironment.setFontScale(2f)
    val clock = Formatters.clock
    Formatters.clock = { TODAY }
    try {
        setContent {
            RakTheme(if (look == "dark") ThemeMode.Dark else ThemeMode.Light) {
                Column(Modifier.fillMaxSize().background(LocalRakColors.current.ground)) {
                    Box(Modifier.weight(1f)) { screen() }
                    if (tab != null) Dock(tab, {}, player = null, instead = bar)
                }
            }
        }
        after()
        waitForIdle()
        assertAccessible("${name}_$look")
        val file = "src/test/screenshots/${name}_$look.png"
        if (window) captureScreenRoboImage(file) else onRoot().captureRoboImage(file)
    } finally {
        Formatters.clock = clock
    }
}
