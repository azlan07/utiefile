package id.rak.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {
    @Test
    fun `sizes use a base of 1000 and a decimal comma`() {
        assertEquals("43,8 GB", Formatters.size(43_800_000_000))
        assertEquals("11,2 MB", Formatters.size(11_200_000))
        assertEquals("412 KB", Formatters.size(412_000))
    }

    @Test
    fun `whole numbers have no decimals`() = assertEquals("128 GB", Formatters.size(128_000_000_000))

    @Test
    fun `small sizes stay in bytes`() {
        assertEquals("0 B", Formatters.size(0))
        assertEquals("999 B", Formatters.size(999))
    }

    @Test
    fun `rounding up moves to the next unit`() = assertEquals("1 MB", Formatters.size(999_960))

    @Test
    fun `terabytes are the largest unit`() = assertEquals("1,5 TB", Formatters.size(1_500_000_000_000))
}
