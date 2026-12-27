package id.rak.app.data.shrink

import id.rak.app.data.files.SteadyZip
import java.io.File
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile

private const val MOST_ENTRIES = 50_000
private const val MOST_BYTES = 2L shl 30

/** Writes a Word, Excel or PowerPoint file again with smaller pictures. Everything else stays byte for byte what it was. */
internal fun shrinkOffice(source: File, target: OutputStream, level: ShrinkLevel, isCancelled: () -> Unit, onProgress: (Float) -> Unit) {
    val start = ByteArray(8).also { bytes -> source.inputStream().use { it.read(bytes) } }
    if (start[0] == 0xD0.toByte() && start[1] == 0xCF.toByte()) throw DocumentProblem(DocumentProblem.Reason.Locked)
    try {
        ZipFile(source).use { zip ->
            val entries = zip.entries().toList()
            if (entries.size > MOST_ENTRIES || entries.sumOf { it.size.coerceAtLeast(0) } > MOST_BYTES) throw DocumentProblem(DocumentProblem.Reason.TooLarge)
            if (entries.any { it.name.startsWith("_xmlsignatures/") }) throw DocumentProblem(DocumentProblem.Reason.Signed)
            if (entries.none { it.name == TYPES }) broken()
            // A PNG that becomes a JPEG gets another name, and everything that points to it has to follow.
            val renamed = HashMap<String, String>()
            val pictures = entries.filter { isPicture(it.name) && it.size > 20_000 }
            val total = entries.sumOf { it.size.coerceAtLeast(0) }.coerceAtLeast(1)
            var done = 0L
            SteadyZip(target).use { out ->
                fun put(name: String, bytes: ByteArray, packed: Boolean) { out.start(ZipEntry(name), asIs = packed); out.write(bytes); out.closeEntry() }
                val taken = entries.mapTo(HashSet()) { it.name }
                val late = ArrayList<ZipEntry>()
                var isFirst = true
                for (entry in entries.sortedBy { it.name != TYPES }) {
                    isCancelled()
                    if (entry.isDirectory) continue
                    done += entry.size.coerceAtLeast(0)
                    onProgress(done.toFloat() / total)
                    if (entry.name == TYPES || entry.name.endsWith(".rels")) { late += entry; continue }
                    val new = if (entry in pictures) smaller(zip, entry, level) else null
                    if (new != null) {
                        var name = entry.name
                        if (new.second) { name = name.substringBeforeLast('.') + ".jpg"; var number = 1; while (name in taken) name = name.substringBeforeLast('.') + "_${number++}.jpg"; taken += name; renamed[entry.name] = name }
                        put(name, new.first, packed = true)
                    } else {
                        out.start(ZipEntry(entry.name), asIs = isPicture(entry.name)); zip.getInputStream(entry).use { it.copyTo(out, 1 shl 16) }; out.closeEntry()
                    }
                    isFirst = false
                }
                for (entry in late) {
                    var text = zip.getInputStream(entry).use { it.readBytes() }.toString(Charsets.UTF_8)
                    if (renamed.isNotEmpty()) text = if (entry.name == TYPES) withJpeg(text) else pointed(text, entry.name, renamed)
                    put(entry.name, text.toByteArray(), packed = false)
                }
                if (isFirst) broken()
            }
        }
    } catch (_: ZipException) { broken() }
}

/** Reads every file inside once more. Whatever went wrong, a damaged document never takes the place of a good one. */
internal fun checkZip(file: File) = try {
    ZipFile(file).use { zip ->
        val buffer = ByteArray(1 shl 16)
        for (entry in zip.entries()) {
            val sum = CRC32()
            zip.getInputStream(entry).use { input -> while (true) { val count = input.read(buffer); if (count < 0) break; sum.update(buffer, 0, count) } }
            if (sum.value != entry.crc) broken()
        }
    }
} catch (_: ZipException) { broken() }

private const val TYPES = "[Content_Types].xml"

private fun isPicture(name: String) = "/media/" in name && name.substringAfterLast('.').lowercase() in setOf("jpg", "jpeg", "png")

/** New bytes, and whether they are a JPEG now although they were not before. Null when it is better left alone. */
private fun smaller(zip: ZipFile, entry: ZipEntry, level: ShrinkLevel): Pair<ByteArray, Boolean>? {
    val isPng = entry.name.endsWith(".png", ignoreCase = true)
    val bytes = zip.getInputStream(entry).use { it.readBytes() }
    if (!isPng && PdfShrink.componentsOf(bytes) !in setOf(1, 3)) return null
    val bitmap = openPicture(level.innerEdge) { bytes.inputStream() } ?: return null
    // What shows through has to stay a PNG, and would only get smaller by losing sharpness.
    if (isPng && bitmap.isSeeThrough()) return null
    val jpeg = bitmap.jpeg(level.innerQuality)
    bitmap.recycle()
    return (jpeg to isPng).takeIf { jpeg.size < bytes.size * if (isPng) 0.6 else 0.85 }
}

private fun withJpeg(types: String): String =
    if (Regex("Extension=\"jpg\"", RegexOption.IGNORE_CASE).containsMatchIn(types)) types else types.replaceFirst(Regex("<(\\w+:)?Default "), "<$1Default Extension=\"jpg\" ContentType=\"image/jpeg\"/>$0")

private val TARGET = Regex("Target=\"([^\"]+)\"")

private fun pointed(rels: String, name: String, renamed: Map<String, String>): String {
    val folder = name.substringBeforeLast("_rels/").trimEnd('/')
    return TARGET.replace(rels) { match ->
        val target = match.groupValues[1]
        val steps = ArrayList<String>()
        for (step in (if (target.startsWith("/")) target else "$folder/$target").split('/')) if (step == "..") steps.removeLastOrNull() else if (step.isNotEmpty() && step != ".") steps += step
        val new = renamed[steps.joinToString("/")] ?: return@replace match.value
        "Target=\"${target.substringBeforeLast('/', "").let { if (it.isEmpty() && '/' !in target) "" else "$it/" }}${new.substringAfterLast('/')}\""
    }
}
