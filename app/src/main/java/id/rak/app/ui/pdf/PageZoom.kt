package id.rak.app.ui.pdf

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset

/** How wide the pages are: from as wide as the screen to four times that. [x] is how much of them lies to the left of the screen. */
@Stable
internal class PageZoom {
    var scale by mutableFloatStateOf(1f)
        private set
    var x by mutableFloatStateOf(0f)
        private set
    var width = 0f

    /**
     * Enlarges around [at], which is measured from the left edge and from the top of the first visible page.
     * Returns how far the list has to go on, so that what was under the fingers stays there.
     */
    fun by(factor: Float, at: Offset): Float {
        val before = scale
        scale = (scale * factor).coerceIn(1f, MOST)
        val real = scale / before
        moveTo((x + at.x) * real - at.x)
        return at.y * (real - 1f)
    }

    fun moveTo(to: Float) { x = to.coerceIn(0f, width * (scale - 1f)) }

    companion object { const val MOST = 4f }
}
