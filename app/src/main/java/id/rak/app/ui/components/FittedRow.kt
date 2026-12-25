package id.rak.app.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt

/**
 * A row whose children never cut off their text. Each child gets the width it needs, spare room is
 * handed out by [share], and when there is too little room the row scrolls sideways.
 */
@Composable
internal fun FittedRow(
    gap: Dp,
    modifier: Modifier = Modifier,
    share: (index: Int) -> Float = { 1f },
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val available = constraints.maxWidth
        Layout(content, Modifier.horizontalScroll(rememberScrollState())) { measurables, _ ->
            val gapPx = gap.roundToPx()
            val needed = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
            val spare = (available - needed.sum() - gapPx * (measurables.size - 1)).coerceAtLeast(0)
            val shares = measurables.indices.map(share)
            // Rounding the running total, not each child, so no pixel is left over at the end.
            var given = 0
            var shared = 0f
            val widths = needed.mapIndexed { i, width ->
                shared += shares[i]
                val upToHere = (spare * shared / shares.sum()).roundToInt()
                width + (upToHere - given).also { given = upToHere }
            }
            val height = measurables.withIndex().maxOfOrNull { (i, child) -> child.minIntrinsicHeight(widths[i]) } ?: 0
            val placeables = measurables.mapIndexed { i, child -> child.measure(Constraints.fixed(widths[i], height)) }
            layout(widths.sum() + gapPx * (measurables.size - 1).coerceAtLeast(0), height) {
                var x = 0
                for (placeable in placeables) {
                    placeable.placeRelative(x, 0)
                    x += placeable.width + gapPx
                }
            }
        }
    }
}
