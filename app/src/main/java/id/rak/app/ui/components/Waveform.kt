package id.rak.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.rak.app.ui.theme.LocalRakColors

const val PLAYER_BARS = 57
const val MINI_BARS = 38

/** Reduces (or stretches) loudness samples to [count] bars, keeping the peak of each group. */
internal fun waveformBars(samples: FloatArray, count: Int): FloatArray {
    if (samples.isEmpty()) return FloatArray(count)
    return FloatArray(count) { bar ->
        val from = (bar.toLong() * samples.size / count).toInt()
        val to = ((bar + 1L) * samples.size / count).toInt().coerceAtLeast(from + 1)
        var peak = 0f
        for (i in from until to) peak = maxOf(peak, samples[i])
        peak.coerceIn(0f, 1f)
    }
}

/**
 * Loudness bars that double as the seek bar. Without [onSeek] it is decoration: the mini player
 * shows progress there, but the only slider is in the full player. While a finger moves over it only [onScrub] is told,
 * and the song jumps once, when the finger lets go.
 */
@Composable
fun Waveform(
    samples: FloatArray,
    /** Read while drawing, so that the moving position does not recompose anything. */
    progress: () -> Float,
    modifier: Modifier = Modifier,
    onSeek: ((Float) -> Unit)? = null,
    onScrub: (Float?) -> Unit = {},
    description: String = "",
    spokenPosition: () -> String? = { null },
    bars: Int = PLAYER_BARS,
    gap: Dp = 3.dp,
    height: Dp = 60.dp,
    played: Color = LocalRakColors.current.primary,
    remaining: Color = LocalRakColors.current.line,
) {
    val heights = remember(samples, bars) { waveformBars(samples, bars) }
    val seek by rememberUpdatedState(onSeek)
    val scrub by rememberUpdatedState(onScrub)
    val interaction = if (onSeek == null) {
        Modifier.clearAndSetSemantics { }
    } else {
        Modifier
            .semantics {
                contentDescription = description
                spokenPosition()?.let { stateDescription = it }
                progressBarRangeInfo = ProgressBarRangeInfo(progress(), 0f..1f)
                setProgress { target -> seek?.invoke(target.coerceIn(0f, 1f)); true }
            }
            .pointerInput(Unit) {
                detectTapGestures { seek?.invoke((it.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                var at: Float? = null
                detectHorizontalDragGestures(
                    onDragEnd = { at?.let { seek?.invoke(it) }; at = null; scrub(null) },
                    onDragCancel = { at = null; scrub(null) },
                ) { change, _ ->
                    change.consume()
                    at = (change.position.x / size.width).coerceIn(0f, 1f).also { scrub(it) }
                }
            }
    }
    Canvas(modifier.then(interaction).height(height)) {
        val gapPx = gap.toPx()
        val barWidth = ((size.width - gapPx * (bars - 1)) / bars).coerceAtLeast(1f)
        val radius = CornerRadius(barWidth / 2)
        val playedBars = progress().coerceIn(0f, 1f) * bars
        for (i in 0 until bars) {
            val barHeight = maxOf(3.dp.toPx(), heights[i] * size.height)
            drawRoundRect(
                color = if (i < playedBars) played else remaining,
                topLeft = Offset(i * (barWidth + gapPx), (size.height - barHeight) / 2),
                size = Size(barWidth, barHeight),
                cornerRadius = radius,
            )
        }
    }
}
