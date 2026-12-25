package id.rak.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NaturalOrderTest {
    private fun sorted(vararg names: String) = names.sortedWith(compareBy(NaturalOrder) { foldForSearch(it) })

    @Test // AC-03-1, TESTING 8
    fun `numbers count as numbers`() =
        assertEquals(listOf("file1.txt", "file2.txt", "file10.txt"), sorted("file10.txt", "file1.txt", "file2.txt"))

    @Test
    fun `leading zeros and long numbers do not break the order`() {
        assertEquals(listOf("a1", "a02", "a10"), sorted("a10", "a02", "a1"))
        assertEquals(listOf("20240101000000000000001", "20240101000000000000002"), sorted("20240101000000000000002", "20240101000000000000001"))
    }

    @Test
    fun `capitals and accents do not split the alphabet`() =
        assertEquals(listOf("apel", "Édith", "edo", "Zebra"), sorted("Zebra", "edo", "Édith", "apel"))

    @Test // TESTING 8
    fun `accents are ignored when searching`() = assertTrue("edith" in foldForSearch("Édith Piaf"))

    @Test
    fun `the comparator is consistent`() {
        val names = listOf("a", "a1", "a01", "a1b", "a10", "b", "1", "01", "", "a 1", "a-1")
        for (x in names) for (y in names) {
            assertEquals(Integer.signum(NaturalOrder.compare(x, y)), -Integer.signum(NaturalOrder.compare(y, x)))
            for (z in names) if (NaturalOrder.compare(x, y) <= 0 && NaturalOrder.compare(y, z) <= 0) assertTrue("$x $y $z", NaturalOrder.compare(x, z) <= 0)
        }
    }
}
