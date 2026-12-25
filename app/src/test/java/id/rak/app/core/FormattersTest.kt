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

    @Test
    fun `counts and months read like in Indonesia`() {
        assertEquals("20.002", Formatters.count(20_002))
        assertEquals("311", Formatters.count(311))
        assertEquals("Desember 2025", Formatters.month("2025-12-01"))
        assertEquals("apa ini", Formatters.month("apa ini"))
    }

    @Test
    fun `dates read like a person says them`() {
        val zone = java.time.ZoneId.of("Asia/Jakarta")
        fun at(text: String) = java.time.LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
        val now = at("2026-12-25T09:30:00")
        assertEquals("hari ini", Formatters.date(at("2026-12-25T00:01:00"), now, zone))
        assertEquals("kemarin", Formatters.date(at("2026-12-24T23:59:00"), now, zone))
        assertEquals("21 Des", Formatters.date(at("2026-12-21T10:00:00"), now, zone))
        assertEquals("21 Des 2025", Formatters.date(at("2025-12-21T10:00:00"), now, zone))
        assertEquals("hari ini 09.14", Formatters.dateTime(at("2026-12-25T09:14:00"), now, zone))
        assertEquals("1 Jan 2027 08.05", Formatters.dateTime(at("2027-01-01T08:05:00"), now, zone))
    }

    @Test
    fun `numbers on the shelf are all in GB`() {
        assertEquals(listOf("0", "<0,1", "0,1", "31,4", "210"), listOf(0L, 4_000, 50_000_000, 31_400_000_000, 210_000_000_000).map(Formatters::gigabytes))
    }
}
