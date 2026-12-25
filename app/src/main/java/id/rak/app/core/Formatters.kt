package id.rak.app.core

import java.math.BigDecimal
import java.math.RoundingMode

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

    private val THOUSAND = BigDecimal(1000)
}
