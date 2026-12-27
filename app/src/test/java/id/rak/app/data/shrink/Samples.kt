package id.rak.app.data.shrink

import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** A PDF made of [objects], numbered from 1. The first one is the catalog. */
fun pdfOf(vararg objects: Any, trailer: String = ""): ByteArray {
    val out = ByteArrayOutputStream()
    fun write(text: String) = out.write(text.toByteArray(Charsets.ISO_8859_1))
    write("%PDF-1.4\n")
    val places = objects.mapIndexed { index, body -> out.size().also { write("${index + 1} 0 obj\n"); if (body is ByteArray) out.write(body) else write(body.toString()); write("\nendobj\n") } }
    val table = out.size()
    write("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n" + places.joinToString("") { "%010d 00000 n \n".format(it) } + "trailer\n<</Size ${objects.size + 1}/Root 1 0 R$trailer>>\nstartxref\n$table\n%%EOF\n")
    return out.toByteArray()
}

fun stream(dict: String, bytes: ByteArray) = "<<$dict/Length ${bytes.size}>>\nstream\n".toByteArray() + bytes + "\nendstream".toByteArray()

/** One page per entry of [pages], which hold drawing commands. /F1 is Helvetica, /F2 its bold, /P1 and /P2 are [pictures]. */
fun paperOf(vararg pages: String, pictures: List<ByteArray> = emptyList(), catalog: String = "", trailer: String = "", more: List<Any> = emptyList()): ByteArray {
    val first = 5
    val afterPages = first + pages.size * 2
    val shown = pictures.indices.joinToString("") { "/P${it + 1} ${afterPages + it} 0 R" }
    val bodies = pages.flatMapIndexed { index, page ->
        listOf("<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]/Contents ${first + index * 2 + 1} 0 R/Resources<</Font<</F1 3 0 R/F2 4 0 R>>/XObject<<$shown>>>>>>", stream("", page.toByteArray(Charsets.ISO_8859_1)))
    }
    return pdfOf(
        "<</Type/Catalog/Pages 2 0 R$catalog>>", "<</Type/Pages/Count ${pages.size}/Kids[${pages.indices.joinToString(" ") { "${first + it * 2} 0 R" }}]>>",
        "<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>", "<</Type/Font/Subtype/Type1/BaseFont/Helvetica-Bold>>", *bodies.toTypedArray(), *pictures.toTypedArray(), *more.toTypedArray(), trailer = trailer,
    )
}

fun line(text: String, x: Int, y: Int, size: Int = 11, font: String = "F1"): String = "BT /$font $size Tf $x $y Td ($text) Tj ET\n"

/** Something like a photo: soft shapes and grain, so that it does not pack to nothing. */
fun photo(width: Int, height: Int, seeThrough: Boolean = false): Bitmap {
    val random = Random(7)
    val pixels = IntArray(width * height) { at ->
        val x = at % width; val y = at / width
        fun part(value: Double) = (value + random.nextInt(24)).toInt().coerceIn(0, 255)
        Color.argb(if (seeThrough) x * 255 / width else 255, part(110 + 90 * Math.sin(x / 60.0)), part(110 + 90 * Math.sin(y / 45.0)), part(110 + 90 * Math.cos((x + y) / 80.0)))
    }
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
}

fun Bitmap.bytes(format: Bitmap.CompressFormat, quality: Int = 95): ByteArray = ByteArrayOutputStream().also { compress(format, quality, it) }.toByteArray()

fun pictureOf(bitmap: Bitmap, more: String = ""): ByteArray = stream("/Type/XObject/Subtype/Image/Width ${bitmap.width}/Height ${bitmap.height}/BitsPerComponent 8/ColorSpace/DeviceRGB/Filter/DCTDecode$more", bitmap.bytes(Bitmap.CompressFormat.JPEG))

fun zipOf(vararg parts: Pair<String, Any>): ByteArray = ByteArrayOutputStream().also { out ->
    ZipOutputStream(out).use { zip -> for ((name, body) in parts) { zip.putNextEntry(ZipEntry(name)); zip.write(body as? ByteArray ?: body.toString().toByteArray()); zip.closeEntry() } }
}.toByteArray()

private const val W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\""
const val TYPES = "<?xml version=\"1.0\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Default Extension=\"png\" ContentType=\"image/png\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>"

/** [body] is what stands in w:body, [links] are relationships such as those to pictures. */
fun wordOf(body: String, vararg more: Pair<String, Any>, links: String = "", head: String = "<?xml version=\"1.0\"?>"): ByteArray = zipOf(
    "[Content_Types].xml" to TYPES,
    "_rels/.rels" to "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"r1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>",
    "word/_rels/document.xml.rels" to "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">$links</Relationships>",
    "word/document.xml" to "$head<w:document $W><w:body>$body</w:body></w:document>", *more,
)

fun paragraph(text: String, look: String = "") = "<w:p>$look<w:r><w:t xml:space=\"preserve\">$text</w:t></w:r></w:p>"
fun ByteArray.entry(name: String): ByteArray? = File.createTempFile("isi", ".zip").let { file ->
    file.writeBytes(this)
    try { ZipFile(file).use { zip -> zip.getEntry(name)?.let { zip.getInputStream(it).readBytes() } } } finally { file.delete() }
}
