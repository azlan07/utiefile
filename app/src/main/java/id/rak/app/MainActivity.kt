package id.rak.app

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.rak.app.ui.shell.AppViewModel
import id.rak.app.ui.shell.RakRoot
import id.rak.app.ui.theme.RakTheme
import id.rak.app.ui.theme.ThemeMode
import id.rak.app.ui.theme.isDark

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as RakApp).container
        setContent {
            val app = viewModel { AppViewModel(container.settings, container.permissions) }
            val state by app.state.collectAsStateWithLifecycle()
            val mode = state?.settings?.theme ?: ThemeMode.System
            val dark = mode.isDark()
            LaunchedEffect(dark) { drawBehindSystemBars(dark) }
            RakTheme(mode, state?.settings?.pureBlack ?: false) { RakRoot(state, app, container) }
        }
    }

    /** The dock paints its own background behind the navigation bar, so the system must not add a tint. */
    private fun drawBehindSystemBars(dark: Boolean) {
        val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
        enableEdgeToEdge(style, style)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
    }

    companion object {
        /** From the playback notification. */
        const val ACTION_OPEN_PLAYER = "id.rak.app.OPEN_PLAYER"
    }
}
