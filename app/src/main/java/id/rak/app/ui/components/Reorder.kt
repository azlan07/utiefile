package id.rak.app.ui.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Moves rows of a list with a finger on their handle. The rows change places while dragging, [onDrop] gets the result. */
@Stable
class Reorder(private val list: LazyListState, private val scope: CoroutineScope, private val onMove: (from: Int, to: Int) -> Unit, private val onDrop: () -> Unit) {
    var dragged by mutableStateOf<Any?>(null)
        private set

    /** How far the dragged row is from its place in the list. */
    var offset by mutableFloatStateOf(0f)
        private set

    private var scrolling: Job? = null

    internal fun start(key: Any) {
        dragged = key
        offset = 0f
        scrolling = scope.launch {
            while (isActive) {
                withFrameNanos { }
                val speed = edgeSpeed()
                if (speed != 0f) {
                    offset += list.scrollBy(speed)
                    swap()
                }
            }
        }
    }

    internal fun drag(delta: Float) {
        offset += delta
        swap()
    }

    internal fun end() {
        scrolling?.cancel()
        if (dragged == null) return
        dragged = null
        offset = 0f
        onDrop()
    }

    private fun swap() {
        val items = list.layoutInfo.visibleItemsInfo
        val own = items.firstOrNull { it.key == dragged } ?: return
        val middle = own.offset + offset + own.size / 2f
        val other = items.firstOrNull { it.key != own.key && middle >= it.offset && middle < it.offset + it.size } ?: return
        onMove(own.index, other.index)
        // The row now belongs elsewhere but must stay under the finger.
        offset += own.offset - if (other.index > own.index) other.offset + other.size - own.size else other.offset
    }

    /** Faster the closer the row is to the edge of the list, at most 14 px per frame. */
    private fun edgeSpeed(): Float {
        val info = list.layoutInfo
        val own = info.visibleItemsInfo.firstOrNull { it.key == dragged } ?: return 0f
        val top = own.offset + offset
        val above = info.viewportStartOffset - top
        val below = top + own.size - info.viewportEndOffset
        return when {
            above > 0 -> -(above / 6f).coerceAtMost(14f)
            below > 0 -> (below / 6f).coerceAtMost(14f)
            else -> 0f
        }
    }
}

@Composable
fun rememberReorder(list: LazyListState, onMove: (from: Int, to: Int) -> Unit, onDrop: () -> Unit): Reorder {
    val scope = rememberCoroutineScope()
    val move by rememberUpdatedState(onMove)
    val drop by rememberUpdatedState(onDrop)
    return remember(list) { Reorder(list, scope, { from, to -> move(from, to) }, { drop() }) }
}

/** The handle of the row with [key]. */
fun Modifier.dragHandle(reorder: Reorder, key: Any): Modifier = pointerInput(reorder, key) {
    detectDragGestures(onDragStart = { reorder.start(key) }, onDragEnd = reorder::end, onDragCancel = reorder::end) { change, amount ->
        change.consume()
        reorder.drag(amount.y)
    }
}
