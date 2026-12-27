package id.rak.app

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.window.SplashScreenView
import androidx.annotation.RequiresApi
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
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    /** What the app was opened for, until a screen has dealt with it. */
    private val requests = MutableStateFlow<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) requests.value = intent
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) splashScreen.setOnExitAnimationListener(::fadeSplash)
        val container = (application as RakApp).container
        setContent {
            val app = viewModel { AppViewModel(container.settings, container.permissions) }
            val state by app.state.collectAsStateWithLifecycle()
            val mode = state?.settings?.theme ?: ThemeMode.System
            val dark = mode.isDark()
            LaunchedEffect(dark) { drawBehindSystemBars(dark) }
            RakTheme(mode, state?.settings?.pureBlack ?: false) { RakRoot(state, app, container, requests) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requests.value = intent
    }

    /** Android would cut from the logo to the app. The logo finishes its short move first, then it melts into the first screen. */
    @RequiresApi(Build.VERSION_CODES.S)
    private fun fadeSplash(splash: SplashScreenView) {
        val shown = splash.iconAnimationStart?.let { java.time.Duration.between(it, java.time.Instant.now()).toMillis() } ?: 0
        val left = (resources.getInteger(R.integer.splash_millis) - shown).coerceIn(0, 360)
        splash.iconView?.animate()?.setStartDelay(left)?.scaleX(1.25f)?.scaleY(1.25f)?.setDuration(SPLASH_FADE)?.start()
        splash.animate().setStartDelay(left).alpha(0f).setDuration(SPLASH_FADE).withEndAction(splash::remove).start()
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
        private const val SPLASH_FADE = 260L
    }
}
