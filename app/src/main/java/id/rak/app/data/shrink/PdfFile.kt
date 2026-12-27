package id.rak.app.data.shrink

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/** Why a document cannot be worked on. */
class DocumentProblem(val reason: Reason) : IOException(reason.name) {
    enum class Reason { Locked, Broken, Signed, TooLarge, Animated }
}

internal fun broken(): Nothing = throw DocumentProblem(DocumentProblem.Reason.Broken)

// What a PDF is made of. Numbers, booleans, null and lists are those of Kotlin.
internal data class PdfName(val value: String)
internal data class PdfRef(val number: Int, val generation: Int)
internal class PdfString(val bytes: ByteArray)
internal class PdfDict(val entries: LinkedHashMap<String, Any?> = LinkedHashMap()) { operator fun get(key: String) = entries[key] }
/** The bytes stay in the file. */
internal class PdfStream(val dict: PdfDict, val source: ByteBuffer, val start: Int, val length: Int) {
    fun raw(): ByteArray = ByteArray(length).also { bytes -> source.duplicate().apply { position(start) }.get(bytes) }
}
/** A word without a slash: an operator, or a keyword such as "obj". */
internal data class PdfWord(val value: String)

private const val DEEPEST = 100

/** Cuts bytes into objects. Used for the file and for the drawing commands of a page. */
internal class PdfLexer(val data: ByteBuffer, var at: Int = 0, private val end: Int = data.limit(), private val refs: Boolean = true) {
    val atEnd: Boolean get() { skipSpace(); return at >= end }

    fun byte(index: Int = at) = if (index in 0 until end) data.get(index).toInt() and 0xFF else -1

    fun skipSpace() {
        while (at < end) when (byte()) {
            0, 9, 10, 12, 13, 32 -> at++
            '%'.code -> while (at < end && byte() != 10 && byte() != 13) at++
            else -> return
        }
    }

    /** The next object. A [PdfWord] with an empty name at the end. */
    fun next(depth: Int = 0): Any? {
        if (depth > DEEPEST) broken()
        skipSpace()
        return when (val c = byte()) {
            -1 -> END
            '/'.code -> { at++; PdfName(name()) }
            '('.code -> text()
            '['.code -> { at++; list(depth) }
            '<'.code -> if (byte(at + 1) == '<'.code) { at += 2; dict(depth) } else hex()
            ']'.code, '}'.code, '{'.code, ')'.code -> { at++; PdfWord(c.toChar().toString()) }
            '>'.code -> { at += if (byte(at + 1) == '>'.code) 2 else 1; CLOSE }
            else -> if (c in DIGITS || c == '+'.code || c == '-'.code || c == '.'.code) number() else word()
        }
    }

    private fun list(depth: Int): List<Any?> {
        val items = ArrayList<Any?>()
        while (true) {
            val item = next(depth + 1)
            if (item is PdfWord) { if (item.value == "]" || item === END) return items else continue }
            items += item
        }
    }

    private fun dict(depth: Int): PdfDict {
        val dict = PdfDict()
        while (true) {
            val key = next(depth + 1)
            if (key === CLOSE || key === END) return dict
            if (key !is PdfName) continue
            val value = next(depth + 1)
            if (value === CLOSE || value === END) return dict
            dict.entries[key.value] = value.takeUnless { it is PdfWord }
        }
    }

    private fun name(): String {
        val out = ByteArrayOutputStream()
        while (at < end) {
            val c = byte()
            if (c in ENDS_WORD) break
            at++
            val high = if (c == '#'.code) hexOf(byte(at)) else -1
            val low = if (high >= 0) hexOf(byte(at + 1)) else -1
            if (low >= 0) { out.write(high * 16 + low); at += 2 } else out.write(c)
        }
        return out.toString("UTF-8")
    }

    private fun word(): Any? {
        val start = at
        while (at < end && byte() !in ENDS_WORD) at++
        if (at == start) { at++; return PdfWord("?") }
        val text = String(CharArray(at - start) { byte(start + it).toChar() })
        return when (text) { "true" -> true; "false" -> false; "null" -> null; else -> PdfWord(text) }
    }

    private fun number(): Any {
        val start = at
        while (at < end && (byte() in DIGITS || byte() == '.'.code || byte() == '-'.code || byte() == '+'.code)) at++
        val text = String(CharArray(at - start) { byte(start + it).toChar() })
        val whole = text.toIntOrNull() ?: return text.toFloatOrNull() ?: text.trimStart('+', '-').substringBefore('-').toFloatOrNull()?.let { if (text.startsWith('-')) -it else it } ?: 0
        if (!refs || whole < 0) return whole
        val back = at // "12 0 R" is one thing
        skipSpace()
        val from = at
        while (byte() in DIGITS && at - from < 6) at++
        if (at > from) {
            var generation = 0
            for (i in from until at) generation = generation * 10 + byte(i) - '0'.code
            skipSpace()
            if (byte() == 'R'.code && byte(at + 1).let { it == -1 || it in ENDS_WORD }) { at++; return PdfRef(whole, generation) }
        }
        at = back
        return whole
    }

    private fun text(): PdfString {
        val out = ByteArrayOutputStream()
        var open = 1
        at++
        while (at < end) {
            var c = byte(at++)
            when (c) {
                '('.code -> open++
                ')'.code -> if (--open == 0) break
                13 -> { if (byte() == 10) at++; c = 10 }
                '\\'.code -> {
                    c = byte(at++)
                    when (c) {
                        'n'.code -> c = 10
                        'r'.code -> c = 13
                        't'.code -> c = 9
                        'b'.code -> c = 8
                        'f'.code -> c = 12
                        13 -> { if (byte() == 10) at++; continue }
                        10 -> continue
                        in '0'.code..'7'.code -> {
                            c -= '0'.code
                            repeat(2) { if (byte() in '0'.code..'7'.code) c = c * 8 + byte(at++) - '0'.code }
                        }
                    }
                }
            }
            out.write(c)
        }
        return PdfString(out.toByteArray())
    }

    private fun hex(): PdfString {
        val out = ByteArrayOutputStream()
        var high = -1
        at++
        while (at < end) {
            val c = byte(at++)
            if (c == '>'.code) break
            val value = hexOf(c)
            if (value < 0) continue
            if (high < 0) high = value else { out.write(high * 16 + value); high = -1 }
        }
        if (high >= 0) out.write(high * 16)
        return PdfString(out.toByteArray())
    }

    companion object {
        val END = PdfWord("")
        private val CLOSE = PdfWord(">>")
        private val DIGITS = '0'.code..'9'.code
        private val ENDS_WORD = setOf(-1, 0, 9, 10, 12, 13, 32) + "()<>[]{}/%".map { it.code }
        private fun hexOf(c: Int) = if (c < 0) -1 else Character.digit(c, 16)
    }
}

/** One page: [box] is what is seen of it, before [rotate] turns it clockwise. */
internal class PdfPage(val dict: PdfDict, val resources: PdfDict?, val box: FloatArray, val rotate: Int)

/**
 * Reads the objects of a PDF. Written for files from anywhere: whatever is wrong with one ends in a [DocumentProblem], and
 * a damaged table of contents is made up from the objects themselves. Files with a password are not opened.
 */
internal class PdfFile private constructor(private val data: ByteBuffer, private val channel: FileChannel?, mend: Boolean = false) : Closeable {
    /** Where object n is: a place in the file, or minus the number of the object stream it is packed in. */
    private val places = HashMap<Int, Long>()
    private val known = object : LinkedHashMap<Int, Any?>(64, 0.75f, true) { override fun removeEldestEntry(eldest: Map.Entry<Int, Any?>) = size > 4_000 }
    private val packed = object : LinkedHashMap<Int, Map<Int, Any?>>(8, 0.75f, true) { override fun removeEldestEntry(eldest: Map.Entry<Int, Map<Int, Any?>>) = size > 8 }
    private var rebuilt = false
    private val opening = HashSet<Int>()
    var trailer = PdfDict()
        private set
    private var base = 0

    val pages: List<PdfPage>

    init {
        base = find("%PDF-", 0, minOf(data.limit(), 2_048)).coerceAtLeast(0)
        val pages = try { followTables(); if (mend) emptyList() else findPages() } catch (locked: DocumentProblem) {
            if (locked.reason == DocumentProblem.Reason.Locked) throw locked
            emptyList()
        }
        this.pages = pages.ifEmpty { rebuild(); findPages() }.ifEmpty { broken() }
    }

    override fun close() { channel?.close() }

    /** Reads every object once. Throws when one is not where it should be. */
    fun checkAll(isCancelled: () -> Unit) { for (number in places.keys.sorted()) { isCancelled(); load(number) } }

    fun resolve(value: Any?): Any? {
        var it = value
        repeat(20) { _ -> it = (it as? PdfRef ?: return it).let { ref -> load(ref.number) } }
        return null
    }
    fun dict(value: Any?): PdfDict? = when (val it = resolve(value)) { is PdfDict -> it; is PdfStream -> it.dict; else -> null }
    fun list(value: Any?): List<Any?>? = resolve(value) as? List<*>
    fun name(value: Any?): String? = (resolve(value) as? PdfName)?.value
    fun number(value: Any?): Float? = (resolve(value) as? Number)?.toFloat()
    fun int(value: Any?): Int? = (resolve(value) as? Number)?.toInt()
    fun numbers(value: Any?): FloatArray? = list(value)?.let { all -> FloatArray(all.size) { number(all[it]) ?: 0f } }

    // Finding things

    private fun find(word: String, from: Int, to: Int): Int {
        for (at in from..to - word.length) if (isAt(word, at)) return at
        return -1
    }

    private fun isAt(word: String, at: Int): Boolean {
        if (at < 0 || at + word.length > data.limit()) return false
        for (i in word.indices) if (data.get(at + i).toInt() != word[i].code) return false
        return true
    }

    private fun followTables() {
        val size = data.limit()
        val mark = (size - 9 downTo maxOf(0, size - 4_096)).firstOrNull { isAt("startxref", it) } ?: broken()
        val seen = HashSet<Int>()
        val waiting = ArrayDeque(listOf(PdfLexer(data, mark + 9).next() as? Int ?: broken()))
        while (waiting.isNotEmpty()) {
            val at = waiting.removeFirst() + base
            if (at !in 0 until size || !seen.add(at)) continue
            val lexer = PdfLexer(data, at)
            lexer.skipSpace()
            val dict = if (isAt("xref", lexer.at)) table(lexer) else tableStream(lexer)
            for ((key, value) in dict.entries) trailer.entries.putIfAbsent(key, value)
            (dict["XRefStm"] as? Int)?.let { waiting.addFirst(it) }
            (dict["Prev"] as? Number)?.let { waiting += it.toInt() }
        }
        refuseLocked()
    }

    private fun refuseLocked() { if (trailer["Encrypt"] != null) throw DocumentProblem(DocumentProblem.Reason.Locked) }

    private fun table(lexer: PdfLexer): PdfDict {
        lexer.at += 4
        while (true) {
            val first = lexer.next()
            if (first == PdfWord("trailer")) return lexer.next() as? PdfDict ?: broken()
            val count = lexer.next() as? Int ?: broken()
            var number = first as? Int ?: broken()
            repeat(count) {
                val place = (lexer.next() as? Number ?: broken()).toLong()
                lexer.next()
                val kind = lexer.next() as? PdfWord ?: broken()
                if (kind.value == "n" && place > 0) places.putIfAbsent(number, place + base) else if (kind.value == "f") places.putIfAbsent(number, 0)
                number++
            }
        }
    }

    private fun tableStream(lexer: PdfLexer): PdfDict {
        val stream = objectAt(lexer.at)?.second as? PdfStream ?: broken()
        val bytes = decode(stream).first
        val widths = numbers(stream.dict["W"])?.map { it.toInt() }?.takeIf { it.size >= 3 && it.all { width -> width in 0..8 } } ?: broken()
        val sections = numbers(stream.dict["Index"])?.map { it.toInt() } ?: listOf(0, int(stream.dict["Size"]) ?: 0)
        var at = 0
        fun field(width: Int): Long { var value = 0L; repeat(width) { value = value shl 8 or (bytes[at++].toLong() and 0xFF) }; return value }
        for ((first, count) in sections.chunked(2).filter { it.size == 2 }) for (number in first until first + count) {
            if (at + widths.sum() > bytes.size) return stream.dict
            val kind = if (widths[0] == 0) 1L else field(widths[0])
            val second = field(widths[1])
            field(widths[2])
            when (kind) {
                1L -> places.putIfAbsent(number, second + base)
                2L -> places.putIfAbsent(number, -second)
                else -> places.putIfAbsent(number, 0)
            }
        }
        return stream.dict
    }

    /** Looks for the objects themselves. Later ones are newer. */
    private fun rebuild() {
        rebuilt = true
        places.clear(); known.clear(); packed.clear()
        val size = data.limit()
        val containers = ArrayList<Int>()
        var at = 0
        while (at < size - 3) {
            val c = data.get(at).toInt()
            if (c == 'o'.code && isAt("obj", at) && !isAt("endobj", at - 3)) {
                var i = at - 1
                fun spaces() { while (i >= 0 && data.get(i).toInt() in SPACES) i-- }
                fun digits(): Int? {
                    val last = i
                    while (i >= 0 && data.get(i) in DIGIT_BYTES && last - i < 9) i--
                    return if (i == last) null else String(CharArray(last - i) { data.get(i + 1 + it).toInt().toChar() }).toInt()
                }
                spaces()
                if (digits() != null) { spaces(); digits()?.let { number -> places[number] = (i + 1).toLong() } }
                at += 3
            } else if (c == 't'.code && isAt("trailer", at)) {
                (tryOrNull { PdfLexer(data, at + 7).next() } as? PdfDict)?.let { trailer.entries.putAll(it.entries) }
                at += 7
            } else at++
        }
        refuseLocked()
        for (number in places.keys.toList()) {
            val dict = tryOrNull { (load(number) as? PdfStream)?.dict } ?: continue
            when ((dict["Type"] as? PdfName)?.value) {
                "ObjStm" -> containers += number
                "XRef" -> for (key in listOf("Root", "Info", "Encrypt")) dict[key]?.let { trailer.entries.putIfAbsent(key, it) }
            }
        }
        refuseLocked()
        for (container in containers) tryOrNull { unpack(container) }?.keys?.forEach { places.putIfAbsent(it, -container.toLong()) }
        if (dict(trailer["Root"])?.get("Pages") == null) {
            places.keys.toList().firstOrNull { number -> tryOrNull { load(number) as? PdfDict }?.get("Type") == PdfName("Catalog") }?.let { trailer.entries["Root"] = PdfRef(it, 0) }
        }
    }

    private inline fun <T> tryOrNull(act: () -> T): T? = try { act() } catch (problem: DocumentProblem) { if (problem.reason == DocumentProblem.Reason.Locked) throw problem else null }

    private fun load(number: Int): Any? {
        if (number in known) return known[number]
        val place = places[number] ?: return null
        if (place == 0L || !opening.add(number)) return null // free, or an object that needs itself to be read
        try {
            val value = if (place < 0) unpack((-place).toInt())[number] else {
                val found = if (place < data.limit()) objectAt(place.toInt()) else null
                if (found?.first != number && !rebuilt) throw DocumentProblem(DocumentProblem.Reason.Broken) // the table lies
                found?.second
            }
            known[number] = value
            return value
        } finally {
            opening -= number
        }
    }

    private fun objectAt(place: Int): Pair<Int, Any?>? {
        val lexer = PdfLexer(data, place)
        val number = lexer.next() as? Int ?: return null
        lexer.next()
        if (lexer.next() != PdfWord("obj")) return null
        val value = lexer.next()
        if (value !is PdfDict) return number to value.takeUnless { it is PdfWord }
        lexer.skipSpace()
        if (!isAt("stream", lexer.at)) return number to value
        var start = lexer.at + 6
        if (lexer.byte(start) == 13) start++
        if (lexer.byte(start) == 10) start++
        val said = int(value["Length"])
        if (said != null && said >= 0 && start.toLong() + said <= data.limit()) {
            val after = PdfLexer(data, start + said).apply { skipSpace() }.at
            if (isAt("endstream", after) || isAt("endobj", after)) return number to PdfStream(value, data, start, said)
        }
        var end = find("endstream", start, data.limit()).takeIf { it >= 0 } ?: data.limit()
        if (end > start && data.get(end - 1).toInt() == 10) end--
        if (end > start && data.get(end - 1).toInt() == 13) end--
        return number to PdfStream(value, data, start, end - start)
    }

    private fun unpack(container: Int): Map<Int, Any?> = packed.getOrPut(container) {
        val stream = load(container) as? PdfStream ?: return emptyMap()
        val bytes = ByteBuffer.wrap(decode(stream).first)
        val first = int(stream.dict["First"]) ?: broken()
        val head = PdfLexer(bytes)
        val index = List((int(stream.dict["N"]) ?: 0).coerceIn(0, 100_000)) { (head.next() as? Int ?: -1) to (head.next() as? Int ?: -1) }
        index.filter { (number, at) -> number >= 0 && at >= 0 && first + at < bytes.limit() }.associate { (number, at) -> number to PdfLexer(bytes, first + at).next().takeUnless { it is PdfWord } }
    }

    // Pages

    private fun findPages(): List<PdfPage> {
        class Step(val node: Any?, val resources: Any?, val media: Any?, val crop: Any?, val rotate: Any?)
        val pages = ArrayList<PdfPage>()
        val seen = HashSet<Any?>()
        val waiting = ArrayDeque(listOf(Step(dict(trailer["Root"])?.get("Pages"), null, null, null, null)))
        while (waiting.isNotEmpty()) {
            val step = waiting.removeFirst()
            if (step.node is PdfRef && !seen.add(step.node)) continue
            val node = dict(step.node) ?: continue
            val here = Step(null, node["Resources"] ?: step.resources, node["MediaBox"] ?: step.media, node["CropBox"] ?: step.crop, node["Rotate"] ?: step.rotate)
            val kids = list(node["Kids"])
            if (kids != null && name(node["Type"]) != "Page") {
                if (waiting.size + kids.size > 200_000) broken()
                for (kid in kids.asReversed()) waiting.addFirst(Step(kid, here.resources, here.media, here.crop, here.rotate))
                continue
            }
            val media = boxOf(here.media) ?: floatArrayOf(0f, 0f, 612f, 792f)
            val crop = boxOf(here.crop)?.let { floatArrayOf(maxOf(it[0], media[0]), maxOf(it[1], media[1]), minOf(it[2], media[2]), minOf(it[3], media[3])) }?.takeIf { it[2] - it[0] > 1 && it[3] - it[1] > 1 }
            pages += PdfPage(node, dict(here.resources), crop ?: media, (((int(here.rotate) ?: 0) % 360) + 360) % 360 / 90 * 90)
        }
        return pages
    }

    private fun boxOf(value: Any?): FloatArray? = numbers(value)?.takeIf { it.size == 4 }?.let { floatArrayOf(minOf(it[0], it[2]), minOf(it[1], it[3]), maxOf(it[0], it[2]), maxOf(it[1], it[3])) }
        ?.takeIf { it[2] - it[0] > 1 && it[3] - it[1] > 1 }

    // Contents

    /** The bytes of a stream, and the name of the picture format that is left, such as "DCTDecode". */
    fun decode(stream: PdfStream): Pair<ByteArray, String?> {
        val filters = when (val it = resolve(stream.dict["Filter"] ?: stream.dict["F"])) { is PdfName -> listOf(it.value); is List<*> -> it.mapNotNull(::name); else -> emptyList() }
        val hints = when (val it = resolve(stream.dict["DecodeParms"] ?: stream.dict["DP"])) { is PdfDict -> listOf(it); is List<*> -> it.map(::dict); else -> emptyList() }
        var bytes = stream.raw()
        filters.forEachIndexed { index, filter ->
            val hint = hints.getOrNull(index)
            bytes = when (filter) {
                "FlateDecode", "Fl" -> unpredicted(inflate(bytes), hint)
                "LZWDecode", "LZW" -> unpredicted(unLzw(bytes, int(hint?.get("EarlyChange")) ?: 1), hint)
                "ASCIIHexDecode", "AHx" -> (PdfLexer(ByteBuffer.wrap(byteArrayOf('<'.code.toByte()) + bytes)).next() as? PdfString)?.bytes ?: ByteArray(0)
                "ASCII85Decode", "A85" -> un85(bytes)
                "RunLengthDecode", "RL" -> unRunLength(bytes)
                "Crypt" -> bytes
                else -> return bytes to filter
            }
        }
        return bytes to null
    }

    private fun unpredicted(bytes: ByteArray, hint: PdfDict?): ByteArray {
        val kind = int(hint?.get("Predictor")) ?: 1
        if (kind < 2) return bytes
        val colors = (int(hint!!["Colors"]) ?: 1).coerceIn(1, 32)
        val bits = int(hint["BitsPerComponent"]) ?: 8
        val row = ((int(hint["Columns"]) ?: 1).coerceAtLeast(1) * colors * bits + 7) / 8
        val step = maxOf(1, colors * bits / 8)
        if (kind == 2) {
            if (bits == 8) for (start in 0 until bytes.size step row) for (i in start + step until minOf(start + row, bytes.size)) bytes[i] = (bytes[i] + bytes[i - step]).toByte()
            return bytes
        }
        val rows = (bytes.size + row) / (row + 1)
        val out = ByteArray(rows * row)
        for (y in 0 until rows) {
            val from = y * (row + 1)
            val to = y * row
            val filter = bytes[from].toInt()
            for (i in 0 until minOf(row, bytes.size - from - 1)) {
                val left = if (i >= step) out[to + i - step].toInt() and 0xFF else 0
                val up = if (y > 0) out[to + i - row].toInt() and 0xFF else 0
                val guess = when (filter) {
                    1 -> left
                    2 -> up
                    3 -> (left + up) / 2
                    4 -> {
                        val corner = if (i >= step && y > 0) out[to + i - row - step].toInt() and 0xFF else 0
                        val p = left + up - corner
                        val a = Math.abs(p - left); val b = Math.abs(p - up); val c = Math.abs(p - corner)
                        if (a <= b && a <= c) left else if (b <= c) up else corner
                    }
                    else -> 0
                }
                out[to + i] = (bytes[from + 1 + i] + guess).toByte()
            }
        }
        return out
    }

    companion object {
        private val SPACES = setOf(0, 9, 10, 12, 13, 32)
        private val DIGIT_BYTES = '0'.code.toByte()..'9'.code.toByte()

        /** The file is looked at where it lies, not read into memory. */
        fun open(file: File, mend: Boolean = false): PdfFile {
            val channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)
            try {
                if (channel.size() > Int.MAX_VALUE) throw DocumentProblem(DocumentProblem.Reason.TooLarge)
                if (channel.size() < 20) broken()
                return PdfFile(channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size()), channel, mend)
            } catch (error: Throwable) {
                channel.close()
                throw if (error is IndexOutOfBoundsException || error is NegativeArraySizeException || error is StackOverflowError) DocumentProblem(DocumentProblem.Reason.Broken) else error
            }
        }

        fun of(bytes: ByteArray) = PdfFile(ByteBuffer.wrap(bytes), null)
    }
}

/** More than any page needs. A stream that claims more is a trap. */
private const val MOST_BYTES = 96 * 1024 * 1024

/** What can still be read counts, even when the end is missing. */
internal fun inflate(bytes: ByteArray): ByteArray = inflate(bytes, bare = false).let { if (it.isEmpty() && bytes.size > 2) inflate(bytes.copyOfRange(2, bytes.size), bare = true) else it }

private fun inflate(bytes: ByteArray, bare: Boolean): ByteArray {
    val inflater = Inflater(bare)
    try {
        inflater.setInput(bytes)
        val out = ByteArrayOutputStream(bytes.size * 3)
        val buffer = ByteArray(32 * 1024)
        while (!inflater.finished()) {
            val count = try { inflater.inflate(buffer) } catch (_: DataFormatException) { break }
            if (count == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
            out.write(buffer, 0, count)
            if (out.size() > MOST_BYTES) throw DocumentProblem(DocumentProblem.Reason.TooLarge)
        }
        return out.toByteArray()
    } finally {
        inflater.end()
    }
}

private fun unLzw(bytes: ByteArray, early: Int): ByteArray {
    val out = ByteArrayOutputStream(bytes.size * 3)
    val table = arrayOfNulls<ByteArray>(4_097)
    for (i in 0..255) table[i] = byteArrayOf(i.toByte())
    var next = 258
    var width = 9
    var last: ByteArray? = null
    var held = 0
    var bits = 0
    for (byte in bytes) {
        held = held shl 8 or (byte.toInt() and 0xFF)
        bits += 8
        if (bits < width) continue
        bits -= width
        val code = held ushr bits and ((1 shl width) - 1)
        held = held and ((1 shl bits) - 1)
        if (code == 257) break
        if (code == 256) { next = 258; width = 9; last = null; continue }
        val before = last
        val now = (if (code < next || before == null) table[code].takeIf { code < 256 || code in 258 until next } else before + before[0]) ?: break
        out.write(now)
        if (out.size() > MOST_BYTES) throw DocumentProblem(DocumentProblem.Reason.TooLarge)
        if (before != null && next < 4_096) table[next++] = before + now[0]
        width = when { next + early >= 4_096 -> 12; next + early >= 2_048 -> 12; next + early >= 1_024 -> 11; next + early >= 512 -> 10; else -> 9 }
        last = now
    }
    return out.toByteArray()
}

private fun un85(bytes: ByteArray): ByteArray {
    val out = ByteArrayOutputStream(bytes.size)
    var group = 0L
    var count = 0
    for (byte in bytes) {
        val c = byte.toInt().toChar()
        if (c == '~') break
        if (c == 'z' && count == 0) { out.write(ByteArray(4)); continue }
        if (c !in '!'..'u') continue
        group = group * 85 + (c - '!')
        if (++count == 5) { for (shift in 24 downTo 0 step 8) out.write((group shr shift).toInt()); group = 0; count = 0 }
    }
    if (count > 1) {
        repeat(5 - count) { group = group * 85 + 84 }
        for (i in 0 until count - 1) out.write((group shr (24 - 8 * i)).toInt())
    }
    return out.toByteArray()
}

private fun unRunLength(bytes: ByteArray): ByteArray {
    val out = ByteArrayOutputStream(bytes.size * 2)
    var at = 0
    while (at < bytes.size) {
        val length = bytes[at++].toInt() and 0xFF
        if (length == 128) break
        if (length < 128) { val count = minOf(length + 1, bytes.size - at); out.write(bytes, at, count); at += count }
        else if (at < bytes.size) { val byte = bytes[at++].toInt(); repeat(257 - length) { out.write(byte) } }
    }
    return out.toByteArray()
}
