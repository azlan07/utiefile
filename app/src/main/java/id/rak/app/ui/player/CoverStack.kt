package id.rak.app.ui.player

import androidx.compose.animation.core.animate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import id.rak.app.R
import id.rak.app.ui.components.CoverArt
import id.rak.app.ui.theme.RakMotion
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SPINE = 14.dp
private val GAP = 4.dp
private const val TURNS_FROM = 0.3f

/** Left edge and width in dp of the cover [slot] places away from the current one. A swipe is a move by part of a slot. */
internal fun coverPlace(slot: Float, size: Float): Pair<Float, Float> = when {
    slot >= 1f -> size + GAP.value + (slot - 1f) * (SPINE.value + GAP.value) to SPINE.value
    slot >= 0f -> lerp(0f, size + GAP.value, slot) to lerp(size, SPINE.value, slot)
    else -> slot * (size + 24f) to size
}

private fun radius(slot: Float) = lerp(12f, 4f, slot.coerceIn(0f, 1f))

/** Which song is in front, as a number that may be in between two while a finger is on it. */
@Stable
private class StackPosition(start: Int, private val scope: CoroutineScope) {
    var value by mutableFloatStateOf(start.toFloat())
    private var moving: Job? = null

    fun drag(delta: Float, index: Int, last: Int) {
        moving?.cancel()
        value = (value + delta).coerceIn((index - 1f).coerceAtLeast(-0.12f), (index + 1f).coerceAtMost(last + 0.12f))
    }

    fun moveTo(target: Int, then: suspend () -> Unit = {}) {
        moving?.cancel()
        moving = scope.launch {
            animate(value, target.toFloat(), animationSpec = RakMotion.player()) { now, _ -> value = now }
            then()
        }
    }

    fun jumpTo(target: Int) {
        moving?.cancel()
        value = target.toFloat()
    }
}

/** The cover of this song with the backs of the next ones beside it, like records in a crate. Swiping flips through them. */
@Composable
internal fun CoverStack(
    state: PlayerUiState, size: Dp, room: Dp, spines: () -> Float,
    onNext: () -> Unit, onPrevious: () -> Unit, onQueue: () -> Unit, modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val position = remember { StackPosition(state.index, scope) }
    val now by rememberUpdatedState(state)
    var shownId by remember { mutableStateOf(state.current.id) }
    LaunchedEffect(state.index, state.current.id) {
        // The same song at a new place in the queue is not a change anyone should see.
        if (state.current.id == shownId || abs(position.value - state.index) > 1.01f) position.jumpTo(state.index) else position.moveTo(state.index)
        shownId = state.current.id
    }
    fun turn(velocity: Float, flick: Float) {
        val moved = position.value - now.index
        val target = when {
            velocity < -flick || moved > TURNS_FROM && velocity < flick -> now.index + 1
            velocity > flick || moved < -TURNS_FROM && velocity > -flick -> now.index - 1
            else -> now.index
        }.coerceIn(0, now.queue.lastIndex)
        if (target > now.index) onNext() else if (target < now.index) onPrevious()
        position.moveTo(target) {
            delay(1_000) // the player did not go along, so the cover must not claim it did
            if (now.index != target) position.moveTo(now.index)
        }
    }

    val sizePx = with(LocalDensity.current) { size.toPx() }
    val flick = with(LocalDensity.current) { 400.dp.toPx() }
    val description = stringResource(R.string.player_cover, state.current.title)
    val nextLabel = stringResource(R.string.action_next)
    val previousLabel = stringResource(R.string.action_previous)
    val queueLabel = stringResource(R.string.action_open_queue)
    val count = ((room - size) / (SPINE + GAP)).toInt().coerceIn(1, 16) + 1
    val front by remember { derivedStateOf { position.value.roundToInt() } }
    Box(modifier.fillMaxWidth().height(size)) {
        for (index in (front - 1).coerceAtLeast(0)..(front + count).coerceAtMost(state.queue.lastIndex)) {
            val song = state.queue[index]
            key(song.id) {
                Box(
                    Modifier.size(size).graphicsLayer {
                        val slot = index - position.value
                        val (left, width) = coverPlace(slot, size.value)
                        val hidden = (size.value - width) / 2
                        translationX = (left - hidden).dp.toPx()
                        alpha = if (slot > 0.5f) spines() else 1f
                        clip = true
                        shape = Middle(hidden.dp.toPx(), radius(slot).dp.toPx())
                    }.drawWithContent {
                        drawContent()
                        // A cover in the colour of the player would otherwise have no edge.
                        val slot = index - position.value
                        val hidden = (size.value - coverPlace(slot, size.value).second).dp.toPx() / 2
                        drawRoundRect(
                            Color.White.copy(alpha = 0.16f), Offset(hidden, 0f), Size(this.size.width - 2 * hidden, this.size.height),
                            CornerRadius(radius(slot).dp.toPx()), style = Stroke(2.dp.toPx()), // half of it is clipped away
                        )
                    },
                ) { CoverArt(song.cover, song.artwork, Modifier.fillMaxSize()) }
            }
        }
        // Gestures and spoken text belong to fixed places, not to covers that move and change.
        Box(
            Modifier
                .size(size)
                .testTag("player-cover")
                .semantics {
                    contentDescription = description
                    role = Role.Image
                    customActions = listOf(
                        CustomAccessibilityAction(nextLabel) { onNext(); true },
                        CustomAccessibilityAction(previousLabel) { onPrevious(); true },
                    )
                }
                .draggable(
                    rememberDraggableState { delta -> position.drag(-delta / sizePx, now.index, now.queue.lastIndex) },
                    Orientation.Horizontal,
                    onDragStopped = { turn(it, flick) },
                ),
        )
        Box(Modifier.fillMaxWidth().height(size).padding(start = size + GAP).clickable(role = Role.Button, onClick = onQueue).semantics { contentDescription = queueLabel })
    }
}

/** The middle of a picture: [side] is cut off left and right. */
private class Middle(private val side: Float, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        Outline.Rounded(RoundRect(Rect(side, 0f, size.width - side, size.height), CornerRadius(radius)))
}
