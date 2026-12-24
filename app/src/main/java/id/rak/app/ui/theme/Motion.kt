package id.rak.app.ui.theme

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * One place for every movement in the app. When the user turns system animations off,
 * Compose applies the end state at once, so no component needs its own check.
 */
object RakMotion {
    /** Play/pause: circle to rounded square. */
    fun <T> press() = spring<T>(dampingRatio = 0.6f, stiffness = 500f)

    /** File tile to check mark. */
    fun <T> select() = spring<T>(dampingRatio = 0.6f, stiffness = 600f)

    /** Active tab growing. */
    fun <T> tab() = spring<T>(dampingRatio = 0.7f, stiffness = 400f)

    /** Dock to full player. */
    fun <T> player() = spring<T>(dampingRatio = 0.85f, stiffness = 380f)

    /** Colour and opacity. */
    fun <T> fade() = tween<T>(durationMillis = 200)
}
