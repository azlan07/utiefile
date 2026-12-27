package id.rak.app.ui.shell

import androidx.compose.ui.graphics.TransformOrigin
import id.rak.app.ui.components.risen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageMotionTest {
    private var now = 10_000L
    private val motion = PageMotion { now }

    @Test
    fun `a page grows from the finger and keeps that place`() {
        motion.touched(0.25f, 0.8f)
        now += 300
        val origin = motion.originOf("a")
        assertEquals(TransformOrigin(0.25f, 0.8f), origin)
        motion.touched(0.9f, 0.1f)
        assertEquals("on the way back it is still the same place", origin, motion.originOf("a"))
        assertEquals(TransformOrigin(0.9f, 0.1f), motion.originOf("b"))
    }

    @Test
    fun `without a finger on the page it only fades`() {
        assertNull(motion.originOf("start"))
        motion.touched(0.5f, 0.5f)
        motion.left()
        assertNull("a tab", motion.originOf("tab"))
        motion.touched(0.5f, 0.5f)
        now += 5_000
        assertNull("long ago", motion.originOf("late"))
    }

    @Test
    fun `the books rise one after the other and all arrive`() {
        for (index in 0 until 6) {
            assertEquals(0f, risen(0f, index, 6))
            assertEquals(1f, risen(1f, index, 6), 0.001f)
        }
        val half = (0 until 6).map { risen(0.4f, it, 6) }
        assertEquals(half.sortedDescending(), half)
        assertTrue(half.first() > half.last())
    }
}
