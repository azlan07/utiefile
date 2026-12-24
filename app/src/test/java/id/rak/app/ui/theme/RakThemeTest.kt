package id.rak.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class RakThemeTest {
    @get:Rule val compose = createComposeRule()

    private var mode by mutableStateOf(ThemeMode.Light)
    private var pureBlack by mutableStateOf(false)
    private var ground = Color.Unspecified
    private var materialBackground = Color.Unspecified

    private fun show() = compose.setContent {
        RakTheme(mode, pureBlack) {
            ground = LocalRakColors.current.ground
            materialBackground = MaterialTheme.colorScheme.background
        }
    }

    @Test
    fun `switching mode applies without recreating`() {
        show()
        compose.runOnIdle { assertEquals(LightRak.ground, ground) }
        mode = ThemeMode.Dark
        compose.runOnIdle { assertEquals(DarkRak.ground, ground); assertEquals(DarkRak.ground, materialBackground) }
    }

    @Test
    fun `pure black only changes the dark theme`() {
        pureBlack = true
        show()
        compose.runOnIdle { assertEquals(LightRak.ground, ground) }
        mode = ThemeMode.Dark
        compose.runOnIdle { assertEquals(Color.Black, ground); assertEquals(Color.Black, materialBackground) }
    }

    @Test
    @Config(qualifiers = "night")
    fun `system mode follows a dark system`() {
        mode = ThemeMode.System
        show()
        compose.runOnIdle { assertEquals(DarkRak.ground, ground) }
    }

    @Test
    fun `system mode follows a light system`() {
        mode = ThemeMode.System
        show()
        compose.runOnIdle { assertEquals(LightRak.ground, ground) }
    }
}
