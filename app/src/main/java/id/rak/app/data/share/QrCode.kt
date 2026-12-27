package id.rak.app.data.share

import kotlin.math.abs

/**
 * A QR code for a web address (ISO/IEC 18004): bytes, error correction M, versions 1 to 10, which is up to 213 bytes.
 * Written here because an address is all utiefile ever needs one for.
 */
class QrCode private constructor(val size: Int, private val dark: Array<BooleanArray>) {
    operator fun get(x: Int, y: Int): Boolean = dark[y][x]

    companion object {
        /** Null when [text] is too long. */
        fun of(text: String): QrCode? {
            val bytes = text.encodeToByteArray()
            val version = (1..10).firstOrNull { bytes.size <= capacity(it) } ?: return null
            return Drawing(version, withCorrection(version, dataOf(version, bytes))).finish()
        }

        private val CORRECTION_PER_BLOCK = intArrayOf(10, 16, 26, 18, 24, 16, 18, 22, 22, 26)
        private val BLOCKS = intArrayOf(1, 1, 1, 2, 2, 4, 4, 4, 5, 5)
        private val CODEWORDS = intArrayOf(26, 44, 70, 100, 134, 172, 196, 242, 292, 346)

        private fun dataWords(version: Int) = CODEWORDS[version - 1] - CORRECTION_PER_BLOCK[version - 1] * BLOCKS[version - 1]
        private fun lengthBits(version: Int) = if (version < 10) 8 else 16
        private fun capacity(version: Int) = (dataWords(version) * 8 - 4 - lengthBits(version)) / 8

        private fun dataOf(version: Int, bytes: ByteArray): IntArray {
            val bits = ArrayList<Boolean>()
            fun add(value: Int, count: Int) { for (i in count - 1 downTo 0) bits += (value shr i) and 1 == 1 }
            add(0b0100, 4)
            add(bytes.size, lengthBits(version))
            for (byte in bytes) add(byte.toInt() and 0xFF, 8)
            val room = dataWords(version) * 8
            repeat(minOf(4, room - bits.size)) { bits += false }
            while (bits.size % 8 != 0) bits += false
            val words = bits.chunked(8) { eight -> eight.fold(0) { sum, bit -> sum * 2 + if (bit) 1 else 0 } }
            return IntArray(dataWords(version)) { words.getOrElse(it) { index -> if ((index - words.size) % 2 == 0) 0xEC else 0x11 } }
        }

        private fun withCorrection(version: Int, data: IntArray): IntArray {
            val count = BLOCKS[version - 1]
            val short = data.size / count
            val shortBlocks = count - data.size % count
            var at = 0
            val blocks = List(count) { index -> data.copyOfRange(at, at + short + if (index < shortBlocks) 0 else 1).also { at += it.size } }
            val corrections = blocks.map { remainder(it, CORRECTION_PER_BLOCK[version - 1]) }
            val out = ArrayList<Int>()
            for (i in 0..short) for (block in blocks) if (i < block.size) out += block[i]
            for (i in 0 until CORRECTION_PER_BLOCK[version - 1]) for (block in corrections) out += block[i]
            return out.toIntArray()
        }

        /** Reed-Solomon over GF(256) with the polynomial 0x11D. */
        private fun remainder(data: IntArray, degree: Int): IntArray {
            val divisor = IntArray(degree).also { it[degree - 1] = 1 }
            var root = 1
            repeat(degree) {
                for (j in 0 until degree) {
                    divisor[j] = times(divisor[j], root)
                    if (j + 1 < degree) divisor[j] = divisor[j] xor divisor[j + 1]
                }
                root = times(root, 2)
            }
            val result = IntArray(degree)
            for (word in data) {
                val factor = word xor result[0]
                result.copyInto(result, 0, 1)
                result[degree - 1] = 0
                for (i in 0 until degree) result[i] = result[i] xor times(divisor[i], factor)
            }
            return result
        }

        private fun times(a: Int, b: Int): Int {
            var product = 0
            for (i in 7 downTo 0) {
                product = (product shl 1) xor ((product ushr 7) * 0x11D)
                product = product xor ((b ushr i) and 1) * a
            }
            return product
        }
    }

    private class Drawing(private val version: Int, words: IntArray) {
        private val size = version * 4 + 17
        private val dark = Array(size) { BooleanArray(size) }
        private val fixed = Array(size) { BooleanArray(size) }

        init {
            for (i in 0 until size) { set(6, i, i % 2 == 0); set(i, 6, i % 2 == 0) }
            finder(3, 3); finder(size - 4, 3); finder(3, size - 4)
            val places = alignment()
            for (x in places) for (y in places) if (!((x == 6 && y == 6) || (x == 6 && y == size - 7) || (x == size - 7 && y == 6))) {
                for (dy in -2..2) for (dx in -2..2) set(x + dx, y + dy, maxOf(abs(dx), abs(dy)) != 1)
            }
            format(0) // keeps the place free
            versionBits()
            fill(words)
        }

        private fun set(x: Int, y: Int, on: Boolean) { dark[y][x] = on; fixed[y][x] = true }

        private fun finder(cx: Int, cy: Int) {
            for (dy in -4..4) for (dx in -4..4) {
                val x = cx + dx
                val y = cy + dy
                if (x in 0 until size && y in 0 until size) set(x, y, maxOf(abs(dx), abs(dy)).let { it != 2 && it != 4 })
            }
        }

        private fun alignment(): List<Int> {
            if (version == 1) return emptyList()
            if (version < 7) return listOf(6, size - 7)
            return listOf(6, (size - 7 + 6) / 2, size - 7)
        }

        /** Error correction level M is 00. */
        private fun format(mask: Int) {
            var rest = mask
            repeat(10) { rest = (rest shl 1) xor ((rest ushr 9) * 0x537) }
            val bits = ((mask shl 10) or rest) xor 0x5412
            fun bit(i: Int) = (bits ushr i) and 1 == 1
            for (i in 0..5) set(8, i, bit(i))
            set(8, 7, bit(6)); set(8, 8, bit(7)); set(7, 8, bit(8))
            for (i in 9..14) set(14 - i, 8, bit(i))
            for (i in 0..7) set(size - 1 - i, 8, bit(i))
            for (i in 8..14) set(8, size - 15 + i, bit(i))
            set(8, size - 8, true)
        }

        private fun versionBits() {
            if (version < 7) return
            var rest = version
            repeat(12) { rest = (rest shl 1) xor ((rest ushr 11) * 0x1F25) }
            val bits = (version shl 12) or rest
            for (i in 0..17) {
                val on = (bits ushr i) and 1 == 1
                set(size - 11 + i % 3, i / 3, on)
                set(i / 3, size - 11 + i % 3, on)
            }
        }

        private fun fill(words: IntArray) {
            var i = 0
            var right = size - 1
            while (right >= 1) {
                if (right == 6) right = 5
                for (step in 0 until size) for (j in 0..1) {
                    val x = right - j
                    val y = if ((right + 1) and 2 == 0) size - 1 - step else step
                    if (!fixed[y][x] && i < words.size * 8) {
                        dark[y][x] = (words[i ushr 3] ushr (7 - (i and 7))) and 1 == 1
                        i++
                    }
                }
                right -= 2
            }
        }

        private fun mask(number: Int) {
            for (y in 0 until size) for (x in 0 until size) {
                val flip = when (number) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (x / 3 + y / 2) % 2 == 0
                    5 -> x * y % 2 + x * y % 3 == 0
                    6 -> (x * y % 2 + x * y % 3) % 2 == 0
                    else -> ((x + y) % 2 + x * y % 3) % 2 == 0
                }
                if (flip && !fixed[y][x]) dark[y][x] = !dark[y][x]
            }
        }

        /** Of the eight masks the one that is easiest to read. */
        fun finish(): QrCode {
            val best = (0..7).minBy { number ->
                mask(number); format(number)
                penalty().also { mask(number) } // the same mask again takes it off
            }
            mask(best); format(best)
            return QrCode(size, dark)
        }

        private fun penalty(): Int {
            var sum = 0
            for (across in listOf(true, false)) for (a in 0 until size) {
                val line = BooleanArray(size) { b -> if (across) dark[a][b] else dark[b][a] }
                var run = 1
                for (b in 1..size) {
                    if (b < size && line[b] == line[b - 1]) { run++; continue }
                    if (run >= 5) sum += run - 2
                    run = 1
                }
                for (b in 0..size - 11) if (LOOKALIKES.any { like -> like.indices.all { line[b + it] == like[it] } }) sum += 40
            }
            for (y in 0 until size - 1) for (x in 0 until size - 1) if (dark[y][x] == dark[y][x + 1] && dark[y][x] == dark[y + 1][x] && dark[y][x] == dark[y + 1][x + 1]) sum += 3
            val share = dark.sumOf { row -> row.count { it } } * 100 / (size * size)
            return sum + abs(share - 50) / 5 * 10
        }

        private companion object {
            /** What a reader could mistake for one of the three corners. */
            val LOOKALIKES = listOf("10111010000", "00001011101").map { text -> text.map { it == '1' } }
        }
    }
}
