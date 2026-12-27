package id.rak.app.data.shrink

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import id.rak.app.data.shrink.DocumentProblem.Reason
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** FR-28: smaller pictures, PDFs and Office files that are still what they were. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ShrinkTest {
    @get:Rule val folder = TemporaryFolder()

    private fun file(bytes: ByteArray): File = folder.newFile().also { it.writeBytes(bytes) }
    private fun pdf(bytes: ByteArray, level: ShrinkLevel = ShrinkLevel.Strong) = ByteArrayOutputStream().also { shrinkPdf(file(bytes), it, level, {}) {} }.toByteArray()
    private fun office(bytes: ByteArray, level: ShrinkLevel = ShrinkLevel.Strong) = ByteArrayOutputStream().also { shrinkOffice(file(bytes), it, level, {}) {} }.toByteArray()
    private fun words(bytes: ByteArray) = PdfFile.open(file(bytes)).use { pdf -> pdf.pages.map { page -> pdf.decode(pdf.resolve(page.dict["Contents"]) as PdfStream).first.decodeToString() } }
    private fun images(bytes: ByteArray) = PdfFile.open(file(bytes)).use { pdf -> pdf.pages.flatMap { page -> pdf.dict(page.resources?.get("XObject"))?.entries?.values.orEmpty().map { pdf.resolve(it) as PdfStream } }.map { (pdf.int(it.dict["Width"]) to pdf.int(it.dict["Height"])) to pdf.decode(it).first } }
    private fun refused(act: () -> Unit) = try { act(); throw AssertionError("Not refused") } catch (problem: DocumentProblem) { problem.reason }

    // Pictures

    @Test // AC-28-1
    fun `a photo gets smaller, stands upright and keeps its date`() {
        val source = file(photo(1_600, 1_200).bytes(Bitmap.CompressFormat.JPEG))
        ExifInterface(source.path).apply { setAttribute(ExifInterface.TAG_ORIENTATION, "6"); setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:12:01 10:00:00"); setAttribute(ExifInterface.TAG_MAKE, "Kamera"); saveAttributes() }
        val target = folder.newFile()
        assertEquals("jpg", target.outputStream().use { shrinkPicture(source, it, ShrinkLevel.Strong) })
        keepNotes(source, target)
        val size = BitmapFactory.decodeFile(target.path)
        assertEquals(960 to 1_280, size.width to size.height)
        assertTrue("${target.length()} of ${source.length()}", target.length() < source.length() / 2)
        val notes = ExifInterface(target.path)
        assertEquals("2026:12:01 10:00:00", notes.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertEquals("Kamera", notes.getAttribute(ExifInterface.TAG_MAKE))
        assertTrue(notes.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) in 0..1) // turned already
    }

    @Test
    fun `each level is smaller than the one before, and nothing is ever enlarged`() {
        val source = file(photo(1_800, 1_300).bytes(Bitmap.CompressFormat.JPEG))
        val sizes = ShrinkLevel.entries.map { level -> ByteArrayOutputStream().also { shrinkPicture(source, it, level) }.size() }
        assertEquals(sizes.sortedDescending(), sizes)
        val small = file(photo(300, 200).bytes(Bitmap.CompressFormat.PNG))
        val out = ByteArrayOutputStream().also { shrinkPicture(small, it, ShrinkLevel.Strong) }.toByteArray()
        assertEquals(300, BitmapFactory.decodeByteArray(out, 0, out.size).width)
    }

    @Test // AC-28-2
    fun `what shows through still does, and an animation is left alone`() {
        val out = ByteArrayOutputStream()
        assertEquals("webp", shrinkPicture(file(photo(600, 400, seeThrough = true).bytes(Bitmap.CompressFormat.PNG)), out, ShrinkLevel.Medium))
        val small = BitmapFactory.decodeByteArray(out.toByteArray(), 0, out.size())
        assertTrue(Color.alpha(small.getPixel(5, 200)) < 20 && Color.alpha(small.getPixel(590, 200)) > 235)
        val moving = "RIFF".toByteArray() + byteArrayOf(60, 0, 0, 0) + "WEBPVP8X".toByteArray() + byteArrayOf(10, 0, 0, 0, 2) + ByteArray(40)
        assertEquals(Reason.Animated, refused { shrinkPicture(file(moving), ByteArrayOutputStream(), ShrinkLevel.Medium) })
        assertEquals(Reason.Broken, refused { shrinkPicture(file("bukan gambar, cuma tulisan".toByteArray()), ByteArrayOutputStream(), ShrinkLevel.Medium) })
    }

    // PDF

    @Test // AC-28-3
    fun `a PDF loses pixels, not words, pages or order`() {
        val picture = pictureOf(photo(1_500, 1_000))
        val old = paperOf(line("Halaman satu", 72, 760) + "q 300 0 0 200 72 400 cm /P1 Do Q", line("Halaman dua", 72, 760), pictures = listOf(picture), trailer = "/Info ${10} 0 R", more = listOf("<</Title(Laporan)/Author(Tim)>>"))
        val new = pdf(old)
        assertTrue("${new.size} of ${old.size}", new.size < old.size / 2)
        assertEquals(words(old), words(new))
        assertEquals(2, words(new).size)
        assertEquals(1_100 to 733, images(new).first().first)
        PdfFile.open(file(new)).use { assertEquals("Laporan", (it.dict(it.trailer["Info"])!!["Title"] as PdfString).bytes.decodeToString()) }
    }

    @Test
    fun `masks stay sharp and gray, and colours outside of RGB are left alone`() {
        val mask = stream("/Type/XObject/Subtype/Image/Width 200/Height 200/BitsPerComponent 8/ColorSpace/DeviceGray", ByteArray(40_000) { (it * 31 % 251).toByte() })
        val print = stream("/Type/XObject/Subtype/Image/Width 200/Height 200/BitsPerComponent 8/ColorSpace/DeviceCMYK", ByteArray(160_000) { (it * 17 % 253).toByte() })
        // Objects 7, 8 and 9: the photo, its mask, and the one for print.
        val old = paperOf(line("Isi", 72, 700), pictures = listOf(pictureOf(photo(1_500, 1_000), "/SMask 8 0 R"), mask, print))
        val new = pdf(old)
        val (first, second, third) = images(new)
        assertTrue(first.second.size < 200_000)
        assertArrayEquals(ByteArray(40_000) { (it * 31 % 251).toByte() }, second.second)
        assertArrayEquals(ByteArray(160_000) { (it * 17 % 253).toByte() }, third.second)
        PdfFile.open(file(new)).use { pdf -> assertEquals(200, pdf.int(pdf.dict((pdf.resolve(pdf.dict(pdf.pages[0].resources!!["XObject"])!!["P1"]) as PdfStream).dict["SMask"])!!["Width"])) }
    }

    @Test
    fun `a picture stored without loss is stored as a photo`() {
        val bitmap = photo(700, 500)
        val pixels = IntArray(350_000).also { bitmap.getPixels(it, 0, 700, 0, 0, 700, 500) }
        val raw = ByteArray(1_050_000) { (pixels[it / 3] shr (16 - it % 3 * 8)).toByte() }
        val old = paperOf("/P1 Do", pictures = listOf(stream("/Type/XObject/Subtype/Image/Width 700/Height 500/BitsPerComponent 8/ColorSpace/DeviceRGB/Filter/FlateDecode", PdfShrink.deflated(raw))))
        val new = pdf(old)
        assertTrue("${new.size} of ${old.size}", new.size < old.size / 4)
        val shown = images(new).single().second.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        assertEquals(700 to 500, shown.width to shown.height)
        for (x in listOf(50, 350, 650)) { val a = bitmap.getPixel(x, 250); val b = shown.getPixel(x, 250); assertTrue(maxOf(Math.abs(Color.red(a) - Color.red(b)), Math.abs(Color.green(a) - Color.green(b)), Math.abs(Color.blue(a) - Color.blue(b))) < 40) }
    }

    @Test // AC-28-4
    fun `signed, locked and damaged documents are refused`() {
        assertEquals(Reason.Signed, refused { pdf(paperOf(line("x", 72, 700), catalog = "/AcroForm<</SigFlags 3/Fields[]>>")) })
        assertEquals(Reason.Signed, refused { pdf(paperOf(line("x", 72, 700), catalog = "/Perms<</DocMDP<</Type/Sig/ByteRange[0 1 2 3]/Contents(x)>>>>")) })
        assertEquals(Reason.Locked, refused { pdf(paperOf(line("x", 72, 700), trailer = "/Encrypt<</Filter/Standard>>")) })
        assertEquals(Reason.Broken, refused { pdf("bukan pdf, hanya teks biasa saja".toByteArray()) })
        assertEquals(Reason.Signed, refused { office(wordOf(paragraph("x"), "_xmlsignatures/sig1.xml" to "<x/>")) })
        assertEquals(Reason.Broken, refused { office(zipOf("catatan.txt" to "halo")) })
    }

    @Test
    fun `an object that is not where the table says is found all the same`() {
        val good = paperOf(line("Masih utuh", 72, 700), more = listOf("<</Isi(rahasia)>>"), trailer = "/Info 7 0 R").toString(Charsets.ISO_8859_1)
        val place = "%010d".format(good.indexOf("7 0 obj"))
        assertTrue(place in good)
        val new = pdf(good.replace(place, "%010d".format(good.indexOf("3 0 obj"))).toByteArray(Charsets.ISO_8859_1))
        assertTrue("Masih utuh" in words(new).single())
    }

    // Office

    @Test // AC-28-5
    fun `pictures of a Word file shrink, and everything that points to them follows`() {
        val links = "<Relationship Id=\"p1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"media/foto.png\"/><Relationship Id=\"p2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"media/ikon.png\"/>"
        val icon = photo(20, 20).bytes(Bitmap.CompressFormat.PNG)
        val old = wordOf(paragraph("Isi"), "word/media/foto.png" to photo(1_400, 900).bytes(Bitmap.CompressFormat.PNG), "word/media/foto.jpg" to icon, "word/media/ikon.png" to icon, links = links)
        val new = office(old)
        assertTrue("${new.size} of ${old.size}", new.size < old.size / 3)
        assertNull(new.entry("word/media/foto.png"))
        val rels = new.entry("word/_rels/document.xml.rels")!!.decodeToString()
        val name = Regex("Id=\"p1\"[^>]*Target=\"([^\"]+)\"").find(rels)!!.groupValues[1]
        assertTrue(name, name.endsWith(".jpg") && name != "media/foto.jpg") // that name was taken
        assertEquals(1_100, new.entry("word/$name")!!.let { BitmapFactory.decodeByteArray(it, 0, it.size) }.width)
        assertTrue("media/ikon.png" in rels)
        assertArrayEquals(icon, new.entry("word/media/ikon.png"))
        assertTrue("Extension=\"jpg\"" in new.entry("[Content_Types].xml")!!.decodeToString())
        assertArrayEquals(old.entry("word/document.xml"), new.entry("word/document.xml"))
    }
}
