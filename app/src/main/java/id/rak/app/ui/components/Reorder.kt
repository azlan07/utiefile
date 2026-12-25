package id.rak.app.ui.components

import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.testTag
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import id.rak.app.R
import id.rak.app.ui.theme.LocalRakColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Moves rows of a list with a finger on their handle. The rows change places while dragging, [onDrop] gets the result. */
@Stable
class Reorder(
    private val list: LazyListState, private val scope: CoroutineScope,
    /** How many items above the rows stay where they are. */
    private val first: Int,
    private val onMove: (from: Int, to: Int) -> Unit, private val onDrop: () -> Unit,
) {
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
        val other = items.firstOrNull { it.key != own.key && it.index >= first && middle >= it.offset && middle < it.offset + it.size } ?: return
        onMove(own.index - first, other.index - first)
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
fun rememberReorder(list: LazyListState, first: Int = 0, onMove: (from: Int, to: Int) -> Unit, onDrop: () -> Unit): Reorder {
    val scope = rememberCoroutineScope()
    val move by rememberUpdatedState(onMove)
    val drop by rememberUpdatedState(onDrop)
    return remember(list, first) { Reorder(list, scope, first, { from, to -> move(from, to) }, { drop() }) }
}

/** [rows] in the order on screen. While a finger moves a row the list belongs to the finger; the owner hears about it once, at the end. */
class Ordered<T>(val rows: List<T>, val reorder: Reorder)

@Composable
fun <T> rememberOrdered(items: List<T>, list: LazyListState, key: (T) -> Any, first: Int = 0, onMove: (from: Int, to: Int) -> Unit): Ordered<T> {
    var order by remember(items) { mutableStateOf(items) }
    var held by remember { mutableStateOf<Any?>(null) }
    val reorder = rememberReorder(
        list, first,
        onMove = { from, to ->
            held = key(order[from])
            order = order.toMutableList().apply { add(to, removeAt(from)) }
        },
        onDrop = {
            val from = items.indexOfFirst { key(it) == held }
            val to = order.indexOfFirst { key(it) == held }
            if (from >= 0 && to >= 0 && from != to) onMove(from, to)
            held = null
        },
    )
    return Ordered(order, reorder)
}

/** The row with [key] follows the finger, the others make room. */
@Composable
fun LazyItemScope.reordered(reorder: Reorder, key: Any): Modifier =
    if (reorder.dragged == key) Modifier.zIndex(1f).graphicsLayer { translationY = reorder.offset }.shadow(6.dp) else Modifier.animateItem()

/** What a drag and a swipe do, for people who use neither. */
@Composable
fun Modifier.rowActions(onUp: (() -> Unit)?, onDown: (() -> Unit)?, removeLabel: String, onRemove: () -> Unit): Modifier {
    val up = stringResource(R.string.queue_move_up)
    val down = stringResource(R.string.queue_move_down)
    return semantics {
        customActions = listOfNotNull(
            onUp?.let { CustomAccessibilityAction(up) { it(); true } },
            onDown?.let { CustomAccessibilityAction(down) { it(); true } },
            CustomAccessibilityAction(removeLabel) { onRemove(); true },
        )
    }
}

/** The part of the row with [key] that can be dragged. [name] is what the row is about. */
@Composable
fun DragHandle(reorder: Reorder, key: Any, name: String) =
    Box(Modifier.dragHandle(reorder, key).size(48.dp).clearAndSetSemantics { testTag = "handle-$name" }, contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_drag_handle), contentDescription = null, tint = LocalRakColors.current.inkMuted)
    }

/** The handle of the row with [key]. */
fun Modifier.dragHandle(reorder: Reorder, key: Any): Modifier = pointerInput(reorder, key) {
    detectDragGestures(onDragStart = { reorder.start(key) }, onDragEnd = reorder::end, onDragCancel = reorder::end) { change, amount ->
        change.consume()
        reorder.drag(amount.y)
    }
}
