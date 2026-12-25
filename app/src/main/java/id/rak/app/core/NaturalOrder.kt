package id.rak.app.core

import java.text.Normalizer

private val accents = Regex("\\p{Mn}+")

/** Lower case without accents, so that "edith" finds "Édith". */
fun foldForSearch(text: String): String {
    if (text.all { it.code < 128 }) return text.lowercase()
    return accents.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase()
}

/**
 * file2 before file10. Compares strings that went through [foldForSearch], so that the folding happens once per name
 * and not once per comparison.
 */
object NaturalOrder : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        var zeros = 0 // "a1" and "a01" are equal numbers, the shorter one goes first if nothing else differs
        while (i < a.length && j < b.length) {
            if (a[i] in '0'..'9' && b[j] in '0'..'9') {
                val startA = i
                val startB = j
                while (i < a.length && a[i] == '0') i++
                while (j < b.length && b[j] == '0') j++
                if (zeros == 0) zeros = (i - startA) - (j - startB)
                val numberA = i
                val numberB = j
                while (i < a.length && a[i] in '0'..'9') i++
                while (j < b.length && b[j] in '0'..'9') j++
                val length = (i - numberA) - (j - numberB)
                if (length != 0) return length
                for (k in 0 until i - numberA) {
                    val digit = a[numberA + k] - b[numberB + k]
                    if (digit != 0) return digit
                }
            } else {
                val letter = a[i] - b[j]
                if (letter != 0) return letter
                i++
                j++
            }
        }
        val rest = (a.length - i) - (b.length - j)
        return if (rest != 0) rest else zeros
    }
}
