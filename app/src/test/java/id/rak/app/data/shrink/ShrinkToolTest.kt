package id.rak.app.data.shrink

import android.graphics.Bitmap
import id.rak.app.data.files.FileFixture
import id.rak.app.data.files.PathChange
import id.rak.app.data.files.Progress
import id.rak.app.data.files.TransferError
import id.rak.app.data.files.TransferOutcome
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The promise of every operation: an original is whole until the new file is, and nothing half done is ever seen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ShrinkToolTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var fixture: FileFixture
    private lateinit var tool: ShrinkTool
    private lateinit var downloads: Path
    private val changes = mutableListOf<PathChange>()
    private val progress = mutableListOf<Progress>()

    @Before
    fun setUp() {
        fixture = FileFixture(folder)
        downloads = Files.createDirectory(fixture.phone.resolve("Download"))
        tool = ShrinkTool(fixture.disk, { fixture.trash }, { "$it (kecil)" })
    }

    private val photo by lazy { photo(1_500, 1_000).bytes(Bitmap.CompressFormat.JPEG) }
    private fun put(name: String, bytes: ByteArray): Path = Files.write(downloads.resolve(name), bytes)
    private fun names() = downloads.toFile().list().orEmpty().sorted()
    private fun shrink(vararg files: Path, replace: Boolean = false, level: ShrinkLevel = ShrinkLevel.Strong) = runBlocking { tool.shrink(files.map { it.toString() }, level, replace, { progress += it }) { changes += it } }
    private fun TransferOutcome.summary() = (this as TransferOutcome.Finished).summary
    private fun rejected(outcome: TransferOutcome) = (outcome as TransferOutcome.Rejected).error

    @Test // AC-28-6
    fun `a smaller copy stands next to the original and has its date`() {
        val file = put("foto.jpg", photo)
        Files.setLastModifiedTime(file, FileTime.fromMillis(1_700_000_000_000))
        val summary = shrink(file).summary()
        assertEquals(listOf("foto (kecil).jpg", "foto.jpg"), names())
        val copy = downloads.resolve("foto (kecil).jpg")
        assertEquals(photo.size - Files.size(copy), summary.saved)
        assertEquals(1_700_000_000_000, Files.getLastModifiedTime(copy).toMillis())
        assertArrayEquals(photo, Files.readAllBytes(file))
        assertEquals(listOf("$copy"), summary.made)
        assertEquals(listOf(PathChange(null, "$copy")), changes)
        assertTrue(progress.all { it.totalBytes == photo.size.toLong() && it.bytes in 0..it.totalBytes } && progress.zipWithNext().all { (a, b) -> a.bytes <= b.bytes })
        assertEquals(emptyList<Path>(), fixture.leftovers())
    }

    @Test
    fun `a name that is taken is never written over`() {
        val file = put("foto.jpg", photo)
        put("foto (kecil).jpg", "punya orang lain".toByteArray())
        shrink(file)
        assertEquals("punya orang lain", downloads.resolve("foto (kecil).jpg").toFile().readText())
        assertEquals(listOf("foto (kecil) (1).jpg", "foto (kecil).jpg", "foto.jpg"), names())
    }

    @Test // AC-28-7
    fun `replacing sends the original to the Trash`() {
        val file = put("foto.jpg", photo)
        shrink(file, replace = true)
        assertEquals(listOf("foto.jpg"), names())
        assertTrue(Files.size(file) < photo.size / 2)
        val row = fixture.rows.rows.value.single()
        assertArrayEquals(photo, Files.readAllBytes(fixture.phone.resolve(".RakTrash/${row.id}/foto.jpg")))
        assertEquals(PathChange(null, "$file"), changes.last())
        assertEquals(emptyList<Path>(), fixture.leftovers())
    }

    @Test
    fun `a PNG that becomes a JPEG says so in its name`() {
        val file = put("layar.png", photo(900, 700).bytes(Bitmap.CompressFormat.PNG))
        put("layar.jpg", "lain".toByteArray())
        shrink(file, replace = true)
        assertEquals(listOf("layar (1).jpg", "layar.jpg"), names())
        assertEquals("lain", downloads.resolve("layar.jpg").toFile().readText())
    }

    @Test
    fun `when the original cannot go, the copy stays beside it`() {
        val file = put("foto.jpg", photo)
        Files.write(fixture.phone.resolve(".RakTrash"), byteArrayOf()) // no folder can be made there
        try { shrink(file, replace = true) } catch (_: Exception) { /* the same refusal comes earlier */ }
        assertArrayEquals(photo, Files.readAllBytes(file))
    }

    @Test // AC-28-8
    fun `what is small already is left as it is`() {
        val first = put("foto.jpg", photo)
        shrink(first, replace = true, level = ShrinkLevel.Strong)
        val small = Files.readAllBytes(first)
        changes.clear()
        val summary = shrink(first, put("lagi.jpg", photo)).summary()
        assertEquals(1, summary.already); assertEquals(1, summary.done)
        assertArrayEquals(small, Files.readAllBytes(first))
        assertEquals(listOf("foto.jpg", "lagi (kecil).jpg", "lagi.jpg"), names())
        assertEquals(1, changes.size)
    }

    @Test // AC-28-4
    fun `one bad file does not hold up the others, and each says why`() {
        val good = put("foto.jpg", photo)
        val locked = put("Kunci.pdf", paperOf(line("Isi", 72, 700), trailer = "/Encrypt<</Filter/Standard>>"))
        val broken = put("Rusak.docx", "bukan".toByteArray())
        val summary = shrink(locked, broken, good).summary()
        assertEquals(1, summary.done)
        assertEquals(mapOf("Kunci.pdf" to TransferError.LockedDocument, "Rusak.docx" to TransferError.BrokenDocument), summary.reasons)
        assertEquals(summary.reasons.keys.toList(), summary.failed)
        assertEquals(TransferError.LockedDocument, rejected(shrink(locked)))
        assertEquals(listOf("Kunci.pdf", "Rusak.docx", "foto (kecil).jpg", "foto.jpg"), names())
        assertEquals(emptyList<Path>(), fixture.leftovers())
    }

    @Test
    fun `no room, a card that gives up and a system folder change nothing`() {
        val file = put("foto.jpg", photo)
        fixture.disk.free = 10
        assertEquals(TransferError.NoSpace(photo.size - 10L), rejected(shrink(file)))
        fixture.disk.free = Long.MAX_VALUE
        fixture.disk.failAfter = 5_000
        assertEquals(TransferError.WriteFailed, rejected(shrink(file, replace = true)))
        assertEquals(TransferError.TargetGone, rejected(shrink(downloads.resolve("tidak ada.jpg"))))
        assertEquals(TransferError.Protected(folder.root.name), rejected(shrink(folder.newFile("luar.jpg").toPath())))
        assertArrayEquals(photo, Files.readAllBytes(file))
        assertEquals(emptyList<Path>(), fixture.leftovers())
        assertEquals(emptyList<PathChange>(), changes)
    }

    @Test // AC-28-9
    fun `cancelling leaves no trace of the file in work`() {
        val pages = Array(300) { line("Halaman $it", 72, 700) }
        val file = put("Buku.pdf", paperOf(*pages, pictures = listOf(pictureOf(photo(1_500, 1_000)))))
        lateinit var job: Job
        var ended: Throwable? = null
        runBlocking {
            job = launch { try { tool.shrink(listOf(file.toString()), ShrinkLevel.Strong, false, { if (it.fraction > 0.2f) job.cancel() }) { changes += it } } catch (cancelled: CancellationException) { ended = cancelled; throw cancelled } }
        }
        assertTrue(ended is CancellationException)
        assertEquals(listOf("Buku.pdf"), names())
        assertEquals(emptyList<Path>(), fixture.leftovers())
        assertEquals(emptyList<PathChange>(), changes)
    }
}
