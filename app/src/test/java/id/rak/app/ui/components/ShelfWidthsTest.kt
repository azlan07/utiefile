package id.rak.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfWidthsTest {
    private val sample = listOf(31.4, 24.8, 12.7, 9.6, 3.6, 2.1).map { (it * 1_000_000_000).toLong() }

    @Test
    fun `design sample gives the documented widths`() {
        val widths = shelfWidths(342f, sample)
        listOf(77f, 67f, 49f, 44f, 35f, 33f).zip(widths).forEach { (expected, actual) -> assertEquals(expected, actual, 1f) }
    }

    @Test
    fun `spines, gaps and lean always fill the shelf exactly`() {
        for (shelf in listOf(312f, 342f, 552f)) {
            assertEquals(shelf, shelfWidths(shelf, sample).sum() + 5 * 3f + 20f, 0.01f)
        }
    }

    @Test
    fun `a kind with no files keeps a readable spine`() {
        val widths = shelfWidths(342f, listOf(100L, 0L, 0L, 0L, 0L, 0L))
        assertTrue(widths.drop(1).all { it == 30f })
    }

    @Test
    fun `an empty phone shares the shelf equally`() {
        val widths = shelfWidths(342f, List(6) { 0L })
        assertEquals(1, widths.map { Math.round(it * 100) }.toSet().size)
        assertEquals(307f, widths.sum(), 0.01f)
    }
}
