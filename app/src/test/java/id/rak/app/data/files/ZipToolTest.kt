package id.rak.app.data.files

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.exists
import kotlin.io.path.name
import kotlin.io.path.readBytes
import kotlin.io.path.readText
import kotlin.io.path.writeBytes
import kotlin.io.path.writeText

class ZipToolTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var fixture: FileFixture
    private lateinit var tool: ZipTool
    private lateinit var downloads: Path
    private val changes = mutableListOf<PathChange>()

    @Before
    fun setUp() {
        fixture = FileFixture(folder)
        tool = ZipTool(fixture.disk)
        downloads = Files.createDirectories(fixture.phone.resolve("Download"))
    }

    private fun zip(name: String, vararg entries: Pair<String, ByteArray>, charset: Charset = Charsets.UTF_8): Path = downloads.resolve(name).also { file ->
        ZipOutputStream(Files.newOutputStream(file), charset).use { zip ->
            for ((path, content) in entries) { zip.putNextEntry(ZipEntry(path)); zip.write(content); zip.closeEntry() }
        }
    }
    private fun extract(zip: Path, onProgress: (Progress) -> Unit = {}) = runBlocking { tool.extract(zip.toString(), downloads.toString(), onProgress) { changes += it } }
    private fun tree(root: Path): List<String> = Files.walk(root).use { all -> all.map { root.relativize(it).toString() }.filter { it.isNotEmpty() && !it.startsWith(TRASH_DIR) }.sorted().toList() }
    private fun leftovers() = fixture.phone.resolve(TRASH_DIR).resolve("parts").toFile().list().orEmpty().toList()

    @Test
    fun `extracting puts everything into a new folder with the name of the ZIP`() {
        val zip = zip("arsip.zip", "a.txt" to "satu".toByteArray(), "foto/b.jpg" to ByteArray(300_000) { 3 }, "kosong/" to ByteArray(0))
        assertEquals(TransferOutcome.Finished(Summary(done = 2)), extract(zip))
        assertEquals(listOf("arsip", "arsip.zip", "arsip/a.txt", "arsip/foto", "arsip/foto/b.jpg", "arsip/kosong"), tree(downloads))
        assertEquals("satu", downloads.resolve("arsip/a.txt").readText())
        assertArrayEquals(ByteArray(300_000) { 3 }, downloads.resolve("arsip/foto/b.jpg").readBytes())
        assertEquals(listOf(PathChange(null, downloads.resolve("arsip").toString())), changes)
        assertEquals(emptyList<String>(), leftovers())
        // A second time nothing is overwritten.
        extract(zip)
        assertTrue(downloads.resolve("arsip (1)/a.txt").exists())
    }

    @Test // AC-08-1, TESTING 7
    fun `entries that point outside are refused, the others arrive`() {
        val zip = zip("jahat.zip", "../../x" to ByteArray(1), "/etc/x" to ByteArray(1), "a/../../y" to ByteArray(1), "..\\z" to ByteArray(1), "baik.txt" to "ya".toByteArray(), "a/./b/../c.txt" to "ya".toByteArray())
        val outcome = extract(zip) as TransferOutcome.Finished
        assertEquals(listOf("Download", "Download/jahat", "Download/jahat.zip", "Download/jahat/a", "Download/jahat/a/c.txt", "Download/jahat/baik.txt"), tree(fixture.phone))
        assertEquals(2, outcome.summary.done)
        assertEquals(listOf("../../x", "/etc/x", "a/../../y", "..\\z"), outcome.summary.failed)
        assertFalse(folder.root.resolve("x").exists())
    }

    @Test
    fun `a bomb stops when the space runs out`() {
        val zip = zip("bom.zip", "besar.bin" to ByteArray(5_000_000))
        fixture.disk.free = 1_000_000
        assertEquals(TransferOutcome.Rejected(TransferError.NoSpace(4_000_000)), extract(zip))
        assertEquals(listOf("bom.zip"), tree(downloads))
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun `a ZIP that lies about its size is stopped too`() {
        val zip = zip("bohong.zip", "besar.bin" to ByteArray(5_000_000))
        // The size in the directory at the end says 10 bytes.
        val bytes = zip.readBytes()
        val directory = (0 until bytes.size - 4).last { bytes[it] == 'P'.code.toByte() && bytes[it + 1] == 'K'.code.toByte() && bytes[it + 2] == 1.toByte() && bytes[it + 3] == 2.toByte() }
        byteArrayOf(10, 0, 0, 0).copyInto(bytes, directory + 24)
        zip.writeBytes(bytes)
        fixture.disk.free = 1_000_000
        val outcome = extract(zip)
        assertFalse("$outcome", downloads.resolve("bohong/besar.bin").exists())
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun `too many entries are refused`() {
        val zip = zip("banyak.zip", *Array(12) { "f$it" to ByteArray(0) })
        assertEquals(TransferOutcome.Rejected(TransferError.TooManyFiles), runBlocking { ZipTool(fixture.disk, maxEntries = 10).extract(zip.toString(), downloads.toString(), {}) {} })
    }

    @Test // AC-08-2
    fun `a password is recognised, not mistaken for damage`() {
        val zip = zip("rahasia.zip", "a.txt" to "satu".toByteArray())
        val bytes = zip.readBytes()
        for (i in 0 until bytes.size - 4) if (bytes[i] == 'P'.code.toByte() && bytes[i + 1] == 'K'.code.toByte()) {
            if (bytes[i + 2] == 3.toByte() && bytes[i + 3] == 4.toByte()) bytes[i + 6] = (bytes[i + 6].toInt() or 1).toByte()
            if (bytes[i + 2] == 1.toByte() && bytes[i + 3] == 2.toByte()) bytes[i + 8] = (bytes[i + 8].toInt() or 1).toByte()
        }
        zip.writeBytes(bytes)
        assertEquals(ZipListing.Encrypted, runBlocking { tool.list(zip.toString()) })
        assertEquals(TransferOutcome.Rejected(TransferError.Encrypted), extract(zip))
    }

    @Test
    fun `damaged files and other files say so`() {
        val broken = downloads.resolve("rusak.zip").also { it.writeText("bukan zip") }
        assertEquals(ZipListing.Broken, runBlocking { tool.list(broken.toString()) })
        assertEquals(TransferOutcome.Rejected(TransferError.BrokenArchive), extract(broken))
        assertEquals(ZipListing.Broken, runBlocking { tool.list(downloads.resolve("tidak ada.zip").toString()) })
    }

    @Test
    fun `the content can be looked at, folders are made up from the paths`() {
        val zip = zip("arsip.zip", "a.txt" to ByteArray(10), "foto/liburan/b.jpg" to ByteArray(20), "../x" to ByteArray(1))
        val listing = runBlocking { tool.list(zip.toString()) } as ZipListing.Ready
        assertEquals(listOf("foto", "a.txt"), listing.children("").map { it.name })
        assertEquals(listOf("liburan"), listing.children("foto").map { it.name })
        assertEquals(listOf("b.jpg" to 20L), listing.children("foto/liburan").map { it.name to it.size })
        assertEquals(2, listing.files)
        assertEquals(30L, listing.bytes)
    }

    @Test
    fun `names from old Windows programs can be read`() {
        val zip = zip("lama.zip", "résumé.txt" to ByteArray(1), charset = Charset.forName("IBM437"))
        assertEquals(listOf("résumé.txt"), (runBlocking { tool.list(zip.toString()) } as ZipListing.Ready).children("").map { it.name })
        extract(zip)
        assertTrue(downloads.resolve("lama/résumé.txt").exists())
    }

    @Test
    fun `stopping leaves nothing behind`() {
        val zip = zip("arsip.zip", *Array(20) { "f$it.bin" to ByteArray(400_000) { i -> (i * it).toByte() } })
        runBlocking {
            lateinit var job: Job
            job = launch(start = CoroutineStart.LAZY) { tool.extract(zip.toString(), downloads.toString(), { if (it.files == 5) job.cancel() }) { changes += it } }
            job.join()
            assertTrue(job.isCancelled)
        }
        assertEquals(listOf("arsip.zip"), tree(downloads))
        assertEquals(emptyList<String>(), leftovers())
        assertEquals(emptyList<PathChange>(), changes)
    }

    @Test
    fun `a new ZIP holds files and folders, and comes out the same`() {
        downloads.resolve("a.txt").writeText("halo ".repeat(1000))
        Files.createDirectories(downloads.resolve("foto/kosong"))
        downloads.resolve("foto/b.jpg").writeBytes(ByteArray(50_000) { (it * 7).toByte() })
        val sources = listOf("a.txt", "foto").map { downloads.resolve(it).toString() }
        val outcome = runBlocking { tool.create(sources, downloads.toString(), "kiriman.zip", {}) { changes += it } }
        assertEquals(TransferOutcome.Finished(Summary(done = 2)), outcome)
        val zip = downloads.resolve("kiriman.zip")
        assertEquals(listOf(PathChange(null, zip.toString())), changes)
        assertTrue(Files.size(zip) < 53_000) // the text shrinks, the photo is only stored
        extract(zip)
        assertEquals("halo ".repeat(1000), downloads.resolve("kiriman/a.txt").readText())
        assertArrayEquals(ByteArray(50_000) { (it * 7).toByte() }, downloads.resolve("kiriman/foto/b.jpg").readBytes())
        assertTrue(downloads.resolve("kiriman/foto/kosong").exists())
        // The name is taken now.
        runBlocking { tool.create(sources, downloads.toString(), "kiriman.zip", {}) {} }
        assertTrue(downloads.resolve("kiriman (1).zip").exists())
    }

    @Test
    fun `protected and unreadable places are refused`() {
        val zip = zip("a.zip", "a.txt" to ByteArray(1))
        fixture.disk.trashOf(fixture.phone)
        assertTrue(runBlocking { tool.extract(zip.toString(), fixture.phone.resolve(TRASH_DIR).toString(), {}) {} } is TransferOutcome.Rejected)
        fixture.disk.failAfter = 0
        val outcome = runBlocking { tool.create(listOf(zip.toString()), downloads.toString(), "b.zip", {}) {} }
        assertTrue("$outcome", outcome is TransferOutcome.Rejected || (outcome as TransferOutcome.Finished).summary.failed.isNotEmpty())
        assertFalse(downloads.resolve("b.zip").exists())
        assertEquals(emptyList<String>(), leftovers())
    }
}
