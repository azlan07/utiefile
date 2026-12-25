package id.rak.app.ui.player

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import id.rak.app.ui.theme.RakMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Let go below this, the player goes back into the dock. */
private const val STAYS_OPEN_FROM = 0.4f

/**
 * How far the player has grown out of the dock: 0 is the mini player, 1 covers the screen. Everything that moves
 * while a finger pulls on it is drawn from this one number.
 */
@Stable
class PlayerSheet(private val scope: CoroutineScope, private val flick: Float, opened: Boolean, private val onOpened: (Boolean) -> Unit) {
    var progress by mutableFloatStateOf(if (opened) 1f else 0f)
        private set

    /** Where it is, or where it is on its way to. */
    var open by mutableStateOf(opened)
        private set

    val visible by derivedStateOf { open || progress > 0f }

    /** Top edge of the dock and the cover in it, in pixels of the window. */
    var dockTop by mutableFloatStateOf(0f)
    var miniCover by mutableStateOf(Offset.Zero)

    private var moving: Job? = null

    fun open() = animateTo(true)

    fun close() = animateTo(false)

    fun drag(delta: Float) {
        moving?.cancel()
        if (dockTop > 0f) progress = (progress - delta / dockTop).coerceIn(0f, 1f)
    }

    /** A flick decides by its direction, letting go gently by the position. */
    fun settle(velocity: Float) = animateTo(
        when {
            velocity < -flick -> true
            velocity > flick -> false
            else -> progress >= STAYS_OPEN_FROM
        },
        velocity,
    )

    /** For the back gesture, which shows where it leads before it is finished. */
    fun peek(target: Float) {
        moving?.cancel()
        progress = target.coerceIn(0f, 1f)
    }

    private fun animateTo(target: Boolean, velocity: Float = 0f) {
        moving?.cancel()
        if (open != target) {
            open = target
            onOpened(target)
        }
        moving = scope.launch {
            val speed = if (dockTop > 0f) -velocity / dockTop else 0f
            animate(progress, if (target) 1f else 0f, speed, RakMotion.player()) { value, _ -> progress = value.coerceIn(0f, 1f) }
        }
    }

    /** Pulling down anywhere on the open player closes it, unless there is still something to scroll back to. */
    internal val nestedScroll = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput || progress >= 1f) return Offset.Zero
            drag(available.y)
            return Offset(0f, available.y)
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
            drag(available.y)
            return Offset(0f, available.y)
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (progress >= 1f) return Velocity.Zero
            settle(available.y)
            return available
        }
    }
}

@Composable
fun rememberPlayerSheet(): PlayerSheet {
    val scope = rememberCoroutineScope()
    var opened by rememberSaveable { mutableStateOf(false) }
    val flick = with(LocalDensity.current) { 400.dp.toPx() }
    return remember { PlayerSheet(scope, flick, opened) { opened = it } }
}

/** Put on the mini player: pulling it up opens the full one. */
@Composable
fun Modifier.pullsUp(sheet: PlayerSheet): Modifier =
    draggable(rememberDraggableState(sheet::drag), Orientation.Vertical, onDragStopped = { sheet.settle(it) })
