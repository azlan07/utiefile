package id.rak.app.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Velocity
import id.rak.app.ui.theme.RakMotion
import kotlin.math.roundToInt

/** A large title that makes room for the list below it, and comes back at the top of that list. */
@Stable
class CollapsingTitle(start: Float = 0f) {
    /** 0 while the title stands there in full, 1 once it is gone. */
    var gone by mutableFloatStateOf(start)
        private set

    /** Whether the owner is on the way down the list. What only stands in the way then may leave. */
    var goingDown by mutableStateOf(false)
        private set

    internal var height by mutableIntStateOf(0)

    val connection = object : NestedScrollConnection {
        // Up: first the title goes, then the list moves.
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset = if (available.y < 0) move(available.y) else Offset.Zero

        // Down: first the list moves, then the title comes.
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (consumed.y != 0f) goingDown = consumed.y < 0
            return if (available.y > 0) { goingDown = false; move(available.y) } else Offset.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            settle()
            return Velocity.Zero
        }
    }

    private fun move(by: Float): Offset {
        if (height == 0) return Offset.Zero
        val before = gone
        gone = (before - by / height).coerceIn(0f, 1f)
        return Offset(0f, (before - gone) * height)
    }

    /** Half a title is no title. */
    private suspend fun settle() {
        if (gone == 0f || gone == 1f) return
        animate(gone, if (gone < 0.5f) 0f else 1f, animationSpec = RakMotion.fade()) { value, _ -> gone = value }
    }

    /** After the list was exchanged for one that may be too short to bring the title back. */
    fun show() {
        gone = 0f
        goingDown = false
    }

    companion object {
        val Saver = Saver<CollapsingTitle, Float>({ if (it.gone < 0.5f) 0f else 1f }, { CollapsingTitle(it) })
    }
}

@Composable
fun rememberCollapsingTitle(): CollapsingTitle = rememberSaveable(saver = CollapsingTitle.Saver) { CollapsingTitle() }

/** The large title itself, or whatever else goes with it. */
@Composable
fun Collapsing(state: CollapsingTitle, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .clipToBounds()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                state.height = placeable.height
                val hidden = (placeable.height * state.gone).roundToInt()
                layout(placeable.width, placeable.height - hidden) { if (hidden < placeable.height) placeable.place(0, -hidden) }
            }
            .graphicsLayer { alpha = (1f - state.gone * 1.4f).coerceAtLeast(0f) },
    ) { content() }
}
