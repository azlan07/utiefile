package id.rak.app.data.files

import id.rak.app.data.shrink.DocumentProblem
import id.rak.app.data.shrink.checkZip
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import kotlin.random.Random

class SteadyZipTest {
    private val text = "teks yang berulang ".repeat(5_000).toByteArray()
    private val picture = Random(1).nextBytes(90_000)

    private fun make(): ByteArray = ByteArrayOutputStream().also { out ->
        SteadyZip(out).use { zip ->
            for (i in 0 until 6) { zip.start(ZipEntry("$i"), asIs = i % 2 == 0); zip.write(if (i % 2 == 0) picture else text) }
        }
    }.toByteArray()

    @Test
    fun `files that are kept and files that are packed can follow each other`() {
        val bytes = make()
        ZipInputStream(bytes.inputStream()).use { zip ->
            for (i in 0 until 6) { assertEquals("$i", zip.nextEntry!!.name); assertArrayEquals(if (i % 2 == 0) picture else text, zip.readBytes()) }
            assertEquals(null, zip.nextEntry)
        }
        assertTrue("text gets smaller, pictures stay: ${bytes.size}", bytes.size in 3 * picture.size..3 * picture.size + text.size / 10)
    }

    /** No test on a computer can notice it, because only Android's own packer makes the mistake. The try on the emulator is in PROGRESS, phase 10. */
    @Test
    fun `nobody changes the level of a ZIP that is being written`() {
        val main = File("src/main/java").also { assertTrue(it.isDirectory) }
        assertEquals(emptyList<String>(), main.walkTopDown().filter { it.extension == "kt" && ".setLevel(" in it.readText() }.map { it.name }.toList())
        assertEquals(listOf("SteadyZip.kt"), main.walkTopDown().filter { it.extension == "kt" && "ZipOutputStream(" in it.readText() }.map { it.name }.toList())
    }

    @Test
    fun `one wrong byte in a finished document is noticed`() {
        val file = File.createTempFile("dokumen", ".docx").apply { deleteOnExit() }
        val bytes = make()
        file.writeBytes(bytes)
        checkZip(file)
        file.writeBytes(bytes.also { it[40_000] = (it[40_000] + 1).toByte() })
        assertThrows(DocumentProblem::class.java) { checkZip(file) }
    }
}
