package id.rak.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * One place for every movement in the app. When the user turns system animations off,
 * Compose applies the end state at once, so no component needs its own check.
 * Where Compose fades by itself (sheets, menus, [androidx.compose.animation.fadeIn]) its own timing stays.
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

    /** What leaves makes room faster than what comes. */
    fun <T> leave() = tween<T>(durationMillis = 90)

    /** A page that grows out of what was tapped. */
    fun <T> page() = tween<T>(durationMillis = 340, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))

    /** The app coming up after it was started. Only once. */
    fun <T> arrive() = tween<T>(durationMillis = 700, easing = LinearEasing)

    /** A page waits until the one before it is almost gone. Two of them at once are a blur of words. */
    fun <T> appear() = tween<T>(durationMillis = 200, delayMillis = 60)

    /** Parts of a page that come up one after the other. */
    fun <T> follow(order: Int) = tween<T>(durationMillis = 320, delayMillis = 60 * order, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))

    /** Colours that follow the cover, and a row that is pointed out. */
    fun <T> tint() = tween<T>(durationMillis = 400)
}

/** Quick away, slow to its place. */
internal val SETTLE = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/** How much smaller a page over everything gets while the back gesture is pulled, before it is let go. */
const val BACK_SHRINKS = 0.12f
