package id.rak.app.ui.files

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp

/**
 * A long press selects a row; keeping the finger down and moving selects everything on the way. Near the top and bottom
 * edge the list scrolls along. It listens before the rows do, so the release after a long press is not also a tap.
 */
@Composable
internal fun Modifier.dragSelect(
    scroll: ScrollableState,
    itemAt: (Offset) -> Int?,
    /** False when the press meant something else. Then moving on selects nothing. */
    onStart: (Int) -> Boolean,
    onReach: (from: Int, to: Int) -> Unit,
): Modifier {
    val haptics = LocalHapticFeedback.current
    val edge = with(LocalDensity.current) { 72.dp.toPx() }
    val find by rememberUpdatedState(itemAt)
    val start by rememberUpdatedState(onStart)
    val reach by rememberUpdatedState(onReach)
    var anchor by remember { mutableStateOf<Int?>(null) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    var speed by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(anchor != null && speed != 0f) {
        while (anchor != null && speed != 0f) {
            withFrameNanos { }
            scroll.scrollBy(speed)
            val from = anchor ?: break
            find(finger)?.let { reach(from, it) }
        }
    }
    return pointerInput(scroll) {
        selectByLongPress(
            onStart = { at ->
                val index = find(at)
                if (index != null) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (start(index)) anchor = index
                }
                index != null
            },
            onMove = { at ->
                finger = at.copy(y = at.y.coerceIn(0f, size.height - 1f))
                speed = when {
                    at.y < edge -> (at.y - edge) / 6
                    at.y > size.height - edge -> (at.y - size.height + edge) / 6
                    else -> 0f
                }
                val from = anchor
                if (from != null) find(finger)?.let { reach(from, it) }
            },
            onEnd = {
                anchor = null
                speed = 0f
            },
        )
    }
}

private suspend fun PointerInputScope.selectByLongPress(onStart: (Offset) -> Boolean, onMove: (Offset) -> Unit, onEnd: () -> Unit) =
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val interrupted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (change.changedToUp() || !change.pressed || event.changes.size > 1) break
                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
            }
        }
        if (interrupted != null || !onStart(down.position)) return@awaitEachGesture
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                event.changes.forEach { it.consume() }
                if (!change.pressed) break
                onMove(change.position)
            }
        } finally {
            onEnd()
        }
    }
