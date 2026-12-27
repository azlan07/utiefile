package id.rak.app.ui.shell

import android.os.SystemClock
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import id.rak.app.ui.theme.RakMotion

/**
 * A folder opens out of the place where it was tapped, and going back it returns there. What was not opened with a finger
 * on the page itself, such as another tab, only fades: a movement that comes from nowhere explains nothing.
 */
@Stable
internal class PageMotion(private val now: () -> Long = SystemClock::uptimeMillis) {
    private var touch: TransformOrigin? = null
    private var touchedAt = 0L
    private val origins = mutableMapOf<String, TransformOrigin?>()

    fun touched(x: Float, y: Float) {
        touch = TransformOrigin(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
        touchedAt = now()
    }

    /** The finger went down outside the pages. */
    fun left() { touch = null }

    /** Asked several times during one transition, so the first answer for a page stays. */
    fun originOf(page: String): TransformOrigin? = origins.getOrPut(page) { touch?.takeIf { now() - touchedAt < FRESH } }

    fun enter(scope: AnimatedContentTransitionScope<NavBackStackEntry>): EnterTransition =
        originOf(scope.targetState.id)?.let { fadeIn(RakMotion.appear()) + scaleIn(RakMotion.page(), SMALL, it) } ?: fadeIn(RakMotion.appear())

    fun exit(scope: AnimatedContentTransitionScope<NavBackStackEntry>): ExitTransition =
        originOf(scope.targetState.id)?.let { fadeOut(RakMotion.leave()) + scaleOut(RakMotion.page(), LARGE, it) } ?: fadeOut(RakMotion.leave())

    fun popEnter(scope: AnimatedContentTransitionScope<NavBackStackEntry>): EnterTransition =
        originOf(scope.initialState.id)?.let { fadeIn(RakMotion.appear()) + scaleIn(RakMotion.page(), LARGE, it) } ?: fadeIn(RakMotion.appear())

    fun popExit(scope: AnimatedContentTransitionScope<NavBackStackEntry>): ExitTransition =
        originOf(scope.initialState.id)?.let { fadeOut(RakMotion.leave()) + scaleOut(RakMotion.page(), SMALL, it) } ?: fadeOut(RakMotion.leave())

    private companion object {
        const val SMALL = 0.86f
        const val LARGE = 1.06f
        /** A tap that loaded something first still counts, one from a while ago does not. */
        const val FRESH = 1_500L
    }
}

/** Notes where the finger goes down, without taking anything away from the page. */
internal fun Modifier.notes(motion: PageMotion) = pointerInput(motion) {
    awaitPointerEventScope {
        while (true) {
            val down = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.changedToDownIgnoreConsumed() } ?: continue
            motion.touched(down.position.x / size.width, down.position.y / size.height)
        }
    }
}

/** The first screen rises a little into place. Once per start: not after turning the phone or coming back. */
@Composable
internal fun Modifier.arrives(): Modifier {
    var done by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (done) 1f else 0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, RakMotion.page())
        done = true
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 28.dp.toPx()
    }
}
