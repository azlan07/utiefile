package id.rak.app.ui.pdf

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class PageZoomTest {
    private val zoom = PageZoom().apply { width = 1000f }

    @Test
    fun `what lies under the fingers stays there`() {
        val at = Offset(300f, 500f)
        val further = zoom.by(2f, at)
        assertEquals(2f, zoom.scale)
        assertEquals((zoom.x + at.x) / 2f, 300f, 0.01f)
        assertEquals(500f, further, 0.01f) // 500 down is now 1000 down
        assertEquals(-500f, zoom.by(0.5f, at.copy(y = at.y + further)), 0.01f)
        assertEquals(0f, zoom.x, 0.01f)
    }

    @Test
    fun `never narrower than the screen, never out of sight`() {
        assertEquals(0f, zoom.by(0.3f, Offset(500f, 500f)), 0.01f)
        assertEquals(1f, zoom.scale)
        zoom.moveTo(400f)
        assertEquals(0f, zoom.x)
        zoom.by(100f, Offset(500f, 0f))
        assertEquals(PageZoom.MOST, zoom.scale)
        zoom.moveTo(99_999f)
        assertEquals(3000f, zoom.x)
        zoom.by(0.5f, Offset(1000f, 0f))
        assertEquals("the right edge stays the edge", 1000f, zoom.x, 0.01f)
    }
}
