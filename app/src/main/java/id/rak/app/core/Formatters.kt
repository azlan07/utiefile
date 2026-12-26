package id.rak.app.core

import androidx.annotation.VisibleForTesting
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

object Formatters {
    private val units = listOf("B", "KB", "MB", "GB", "TB")

    /** Base 1000 like Android's own settings, at most one decimal, decimal comma: "43,8 GB". */
    fun size(bytes: Long): String {
        var value = BigDecimal(bytes)
        var unit = 0
        while (unit < units.lastIndex && value.setScale(if (unit == 0) 0 else 1, RoundingMode.HALF_UP) >= THOUSAND) {
            value = value.movePointLeft(3)
            unit++
        }
        val rounded = value.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
        return "${rounded.replace('.', ',')} ${units[unit]}"
    }

    /** Only the number, always in GB: next to each other on the shelf, "210" and "31,4" would lie about their sizes. */
    fun gigabytes(bytes: Long): String {
        val rounded = BigDecimal(bytes).movePointLeft(9).setScale(1, RoundingMode.HALF_UP)
        return if (bytes > 0 && rounded.signum() == 0) "<0,1" else rounded.stripTrailingZeros().toPlainString().replace('.', ',')
    }

    /** Decides what is today. Screenshots stop it, or they would be out of date tomorrow. */
    @VisibleForTesting internal var clock: () -> Long = System::currentTimeMillis

    /** "hari ini", "kemarin", "21 Des", and with the year when it is not this one. */
    fun date(millis: Long, now: Long = clock(), zone: ZoneId = ZoneId.systemDefault()): String =
        date(Instant.ofEpochMilli(millis).atZone(zone), Instant.ofEpochMilli(now).atZone(zone).toLocalDate())

    /** The same with the time: "hari ini 09.14". */
    fun dateTime(millis: Long, now: Long = clock(), zone: ZoneId = ZoneId.systemDefault()): String {
        val at = Instant.ofEpochMilli(millis).atZone(zone)
        return "${date(at, Instant.ofEpochMilli(now).atZone(zone).toLocalDate())} ${two(at.hour)}.${two(at.minute)}"
    }

    private fun date(at: ZonedDateTime, today: LocalDate): String {
        val day = at.toLocalDate()
        return when {
            day == today -> "hari ini"
            day == today.minusDays(1) -> "kemarin"
            day.year == today.year -> "${day.dayOfMonth} ${months[day.monthValue - 1]}"
            else -> "${day.dayOfMonth} ${months[day.monthValue - 1]} ${day.year}"
        }
    }

    /** "4:12", and "1:04:12" from an hour on. */
    fun duration(millis: Long): String {
        val seconds = (millis / 1000).coerceAtLeast(0)
        val hours = seconds / 3600
        val minutes = seconds / 60 % 60
        val rest = two((seconds % 60).toInt())
        return if (hours > 0) "$hours:${two(minutes.toInt())}:$rest" else "$minutes:$rest"
    }

    /** "8.412" */
    fun count(number: Int): String = number.toString().reversed().chunked(3).joinToString(".").reversed()

    /** "Desember 2025" for "2025-12-01" with whatever may follow. */
    fun month(key: String): String {
        val name = key.drop(5).take(2).toIntOrNull()?.let { longMonths.getOrNull(it - 1) } ?: return key
        return "$name ${key.take(4)}"
    }

    private fun two(number: Int) = number.toString().padStart(2, '0')

    private val months = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
    private val longMonths = listOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")
    private val THOUSAND = BigDecimal(1000)
}
