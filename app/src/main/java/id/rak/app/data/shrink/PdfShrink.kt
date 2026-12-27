package id.rak.app.data.shrink

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.math.BigDecimal
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream

private const val PACK = 150

/** Writes a PDF again: with smaller pictures, everything packed, and without what no page uses any more. Text stays text. */
internal class PdfShrink(private val pdf: PdfFile, private val level: ShrinkLevel, private val out: OutputStream, private val isCancelled: () -> Unit, private val onProgress: (Float) -> Unit) {
    private val numbers = HashMap<Int, Int>()
    private val waiting = ArrayDeque<PdfRef>()
    /** Kind, place, and index of every object, as the table at the end needs them. */
    private val table = ArrayList<IntArray?>()
    /** Pictures that say how much of another one shows through. They have to stay gray, which a JPEG from Android is not. */
    private val masks = HashSet<Int>()
    private var written = 0L
    private var pack = ArrayList<Pair<Int, ByteArray>>()

    fun run() {
        refuseSigned()
        write("%PDF-1.5\n%âãÏÓ\n".toByteArray(Charsets.ISO_8859_1))
        table += null // number 0 is not used
        val root = numberOf(pdf.trailer["Root"] as? PdfRef ?: broken())
        val info = (pdf.trailer["Info"] as? PdfRef)?.takeIf { pdf.dict(it) != null }?.let(::numberOf)
        var done = 0
        while (true) {
            val ref = waiting.removeFirstOrNull() ?: break
            isCancelled()
            onProgress((done++ / numbers.size.toFloat()).coerceAtMost(1f))
            val number = numbers.getValue(ref.number)
            val value = pdf.resolve(ref)
            if (value is PdfStream) stream(number, value) else {
                pack += number to bytes(value)
                if (pack.size >= PACK) flush()
            }
        }
        flush()
        end(root, info)
    }

    private fun refuseSigned() {
        val form = pdf.dict(pdf.dict(pdf.trailer["Root"])?.get("AcroForm"))
        if ((pdf.int(form?.get("SigFlags")) ?: 0) and 1 != 0) throw DocumentProblem(DocumentProblem.Reason.Signed)
    }

    private fun numberOf(ref: PdfRef): Int = numbers.getOrPut(ref.number) { waiting += ref; table += null; table.size - 1 }

    private fun write(bytes: ByteArray) { out.write(bytes); written += bytes.size }

    private fun begin(number: Int) { table[number] = intArrayOf(1, place(), 0); write("$number 0 obj\n".toByteArray()) }
    private fun place() = if (written < Int.MAX_VALUE) written.toInt() else throw DocumentProblem(DocumentProblem.Reason.TooLarge)

    private fun flush() {
        if (pack.isEmpty()) return
        val body = ByteArrayOutputStream()
        val index = StringBuilder()
        table += null
        val container = table.size - 1
        pack.forEachIndexed { at, (number, bytes) -> index.append(number).append(' ').append(body.size()).append(' '); body.write(bytes); body.write(10); table[number] = intArrayOf(2, container, at) }
        val head = index.toString().toByteArray()
        val packed = deflated(head + body.toByteArray())
        begin(container)
        write("<</Type/ObjStm/N ${pack.size}/First ${head.size}/Filter/FlateDecode/Length ${packed.size}>>stream\n".toByteArray()); write(packed); write("\nendstream\nendobj\n".toByteArray())
        pack = ArrayList()
    }

    private fun end(root: Int, info: Int?) {
        table += null
        val number = table.size - 1
        val start = place()
        table[number] = intArrayOf(1, start, 0)
        val rows = ByteArrayOutputStream(table.size * 7)
        for (entry in table) {
            val (kind, at, more) = entry ?: intArrayOf(0, 0, 0)
            rows.write(kind)
            for (shift in listOf(24, 16, 8, 0)) rows.write(at ushr shift)
            rows.write(more ushr 8); rows.write(more)
        }
        val packed = deflated(rows.toByteArray())
        write("$number 0 obj\n<</Type/XRef/Size ${table.size}/W[1 4 2]/Root $root 0 R${if (info != null) "/Info $info 0 R" else ""}".toByteArray())
        (pdf.trailer["ID"])?.let { write("/ID".toByteArray()); write(bytes(pdf.resolve(it))) }
        write("/Filter/FlateDecode/Length ${packed.size}>>stream\n".toByteArray()); write(packed); write("\nendstream\nendobj\nstartxref\n$start\n%%EOF\n".toByteArray())
    }

    private fun stream(number: Int, stream: PdfStream) {
        val picture = if (pdf.name(stream.dict["Subtype"]) == "Image" && number !in masks) smaller(stream) else null
        val dict = LinkedHashMap(stream.dict.entries)
        val body = if (picture != null) {
            for (key in listOf("Filter", "DecodeParms", "Decode", "ColorSpace", "BitsPerComponent", "Width", "Height", "Intent")) if (key != "ColorSpace" || picture.color != null) dict.remove(key)
            dict["Width"] = picture.width; dict["Height"] = picture.height; dict["BitsPerComponent"] = 8
            dict["Filter"] = PdfName(picture.filter)
            if (picture.color != null) dict["ColorSpace"] = PdfName(picture.color)
            picture.bytes
        } else {
            val raw = stream.raw()
            val plain = if (stream.dict["Filter"] == null && stream.dict["F"] == null && raw.size > 100) raw else null
            val packed = plain?.let(::deflated)?.takeIf { it.size < raw.size }
            if (packed != null) dict["Filter"] = PdfName("FlateDecode")
            packed ?: raw
        }
        dict["Length"] = body.size
        begin(number)
        write(bytes(PdfDict(dict))); write("stream\n".toByteArray()); write(body); write("\nendstream\nendobj\n".toByteArray())
    }

    // Pictures

    private class Picture(val width: Int, val height: Int, val filter: String, val color: String?, val bytes: ByteArray)

    /** Null when it is of a kind that would suffer, or would not get smaller. */
    private fun smaller(stream: PdfStream): Picture? {
        val dict = stream.dict
        val width = pdf.int(dict["Width"]) ?: return null
        val height = pdf.int(dict["Height"]) ?: return null
        if (stream.length < 12_000 || width < 32 || height < 32 || width.toLong() * height > 120_000_000 || pdf.resolve(dict["ImageMask"]) == true || dict["Decode"] != null || pdf.dict(pdf.resolve(dict["DecodeParms"]))?.get("ColorTransform") != null || pdf.dict(dict["SMask"])?.get("Matte") != null || pdf.resolve(dict["Mask"]) is List<*>) return null
        val space = pdf.resolve(dict["ColorSpace"])
        val kind = pdf.name(space) ?: pdf.name((space as? List<*>)?.firstOrNull()) ?: return null
        val parts = when (kind) {
            "DeviceRGB", "CalRGB" -> 3
            "DeviceGray", "CalGray" -> 1
            "ICCBased" -> pdf.int(pdf.dict((space as? List<*>)?.getOrNull(1))?.get("N")) ?: return null
            "Indexed" -> 0
            else -> return null
        }
        val (bytes, format) = try { pdf.decode(stream) } catch (_: DocumentProblem) { return null }
        val bitmap = when {
            format == "DCTDecode" || format == "DCT" -> { if (componentsOf(bytes) !in setOf(1, 3) || componentsOf(bytes) != parts) return null; openPicture(level.innerEdge) { bytes.inputStream() } }
            format != null || pdf.int(dict["BitsPerComponent"]) != 8 -> null
            else -> pixels(bytes, width, height, parts, if (parts == 0) palette(space as List<*>) ?: return null else null, level.innerEdge)
        } ?: return null
        val jpeg = bitmap.jpeg(level.innerQuality)
        val new = Picture(bitmap.width, bitmap.height, "DCTDecode", if (parts == 3) null else "DeviceRGB", jpeg)
        bitmap.recycle()
        // Drawings with few colours are small already, and sharp edges suffer most.
        return new.takeIf { jpeg.size < stream.length * if (format == null) 0.6 else 0.85 }
    }

    /** Colours of an "Indexed" picture, three bytes each. */
    private fun palette(space: List<*>): ByteArray? {
        val base = pdf.resolve(space.getOrNull(1))
        val parts = when (pdf.name(base) ?: pdf.name((base as? List<*>)?.firstOrNull())) { "DeviceRGB", "CalRGB" -> 3; "DeviceGray", "CalGray" -> 1; "ICCBased" -> pdf.int(pdf.dict((base as? List<*>)?.getOrNull(1))?.get("N")); else -> null }
        val table = when (val it = pdf.resolve(space.getOrNull(3))) { is PdfString -> it.bytes; is PdfStream -> pdf.decode(it).first; else -> return null }
        return when (parts) { 3 -> table; 1 -> ByteArray(table.size * 3) { table[it / 3] }; else -> null }
    }

    private fun pixels(bytes: ByteArray, width: Int, height: Int, parts: Int, palette: ByteArray?, edge: Int): Bitmap? {
        val size = maxOf(parts, 1)
        if (bytes.size < width.toLong() * height * size) return null
        // Rows are averaged down while they are read, so that the full picture never stands in memory twice.
        var step = 1
        while (maxOf(width, height) / (step * 2) >= edge) step *= 2
        val wide = width / step
        val high = height / step
        val bitmap = Bitmap.createBitmap(wide, high, Bitmap.Config.ARGB_8888)
        val row = IntArray(wide)
        val sums = IntArray(wide * 3)
        for (y in 0 until high) {
            sums.fill(0)
            for (inner in 0 until step) {
                var at = (y * step + inner) * width * size
                for (x in 0 until wide * step) {
                    val to = x / step * 3
                    when {
                        palette != null -> { val color = (bytes[at].toInt() and 0xFF) * 3; if (color + 2 < palette.size) for (part in 0..2) sums[to + part] += palette[color + part].toInt() and 0xFF }
                        size == 1 -> { val gray = bytes[at].toInt() and 0xFF; for (part in 0..2) sums[to + part] += gray }
                        else -> for (part in 0..2) sums[to + part] += bytes[at + part].toInt() and 0xFF
                    }
                    at += size
                }
            }
            val count = step * step
            for (x in 0 until wide) row[x] = (0xFF shl 24) or (sums[x * 3] / count shl 16) or (sums[x * 3 + 1] / count shl 8) or sums[x * 3 + 2] / count
            bitmap.setPixels(row, 0, wide, 0, y, wide, 1)
        }
        val longest = maxOf(wide, high)
        return if (longest <= edge) bitmap else Bitmap.createScaledBitmap(bitmap, (wide.toLong() * edge / longest).toInt().coerceAtLeast(1), (high.toLong() * edge / longest).toInt().coerceAtLeast(1), true).also { bitmap.recycle() }
    }

    // Objects as bytes

    private fun bytes(value: Any?): ByteArray = ByteArrayOutputStream().also { put(value, it) }.toByteArray()

    private fun put(value: Any?, to: ByteArrayOutputStream) {
        fun text(it: String) = to.write(it.toByteArray(Charsets.ISO_8859_1))
        when (value) {
            is PdfRef -> if (pdf.resolve(value) == null) text("null") else text("${numberOf(value)} 0 R")
            is PdfName -> name(value.value, to)
            is PdfString -> { text("<"); for (byte in value.bytes) { to.write(HEX[byte.toInt() shr 4 and 15].code); to.write(HEX[byte.toInt() and 15].code) }; text(">") }
            is PdfDict -> {
                if (value["ByteRange"] != null && value["Contents"] != null) throw DocumentProblem(DocumentProblem.Reason.Signed)
                text("<<")
                for ((key, item) in value.entries) if (key !in LEFT_OUT) {
                    if (key == "SMask" && item is PdfRef && pdf.resolve(item) != null) masks += numberOf(item)
                    name(key, to); text(" "); put(item, to) }
                text(">>")
            }
            is List<*> -> { text("["); value.forEachIndexed { index, item -> if (index > 0) text(" "); put(item, to) }; text("]") }
            is Boolean, is Int, is Long -> text(value.toString())
            is Number -> text(BigDecimal(value.toString()).stripTrailingZeros().toPlainString())
            else -> text("null")
        }
    }

    private fun name(name: String, to: ByteArrayOutputStream) {
        to.write('/'.code)
        for (c in name) if (c in '!'..'~' && c !in "#/()<>[]{}%") to.write(c.code) else { to.write('#'.code); to.write(HEX[c.code shr 4 and 15].code); to.write(HEX[c.code and 15].code) }
    }

    internal companion object {
        private const val HEX = "0123456789ABCDEF"
        /** Small previews, and notes of the program that made the file. */
        private val LEFT_OUT = setOf("Thumb", "PieceInfo")

        fun deflated(bytes: ByteArray): ByteArray = ByteArrayOutputStream(bytes.size / 2 + 32).also { out -> val deflater = Deflater(Deflater.BEST_COMPRESSION); DeflaterOutputStream(out, deflater).use { it.write(bytes) }; deflater.end() }.toByteArray()

        /** One for gray, three for colour, four for print. */
        fun componentsOf(jpeg: ByteArray): Int {
            var at = 2
            while (at + 9 < jpeg.size) {
                if (jpeg[at] != 0xFF.toByte()) return -1
                val kind = jpeg[at + 1].toInt() and 0xFF
                if (kind == 0xFF) { at++; continue }
                if (kind in 0xC0..0xCF && kind != 0xC4 && kind != 0xC8 && kind != 0xCC) return jpeg[at + 9].toInt() and 0xFF
                at += 2 + ((jpeg[at + 2].toInt() and 0xFF) shl 8 or (jpeg[at + 3].toInt() and 0xFF))
            }
            return -1
        }
    }
}

/** Returns the number of pages. */
internal fun shrinkPdf(source: File, out: OutputStream, level: ShrinkLevel, isCancelled: () -> Unit, onProgress: (Float) -> Unit): Int {
    // A first walk without writing finds out whether the table of contents can be trusted. If not, it is made up anew.
    val pdf = PdfFile.open(source).let { first ->
        try { first.checkAll(isCancelled); first } catch (problem: DocumentProblem) { first.close(); if (problem.reason != DocumentProblem.Reason.Broken) throw problem; PdfFile.open(source, mend = true) } catch (error: Throwable) { first.close(); throw error }
    }
    return pdf.use { PdfShrink(it, level, out, isCancelled, onProgress).run(); it.pages.size }
}

/** A second look: whatever went wrong, a damaged file never takes the place of a good one. */
internal fun checkPdf(file: File, pages: Int) = PdfFile.open(file).use { if (it.pages.size != pages) broken() }
