package id.rak.app.data.files

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileOperatorTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var fx: FileFixture
    private val asked = mutableListOf<Conflict>()
    private val changes = mutableListOf<PathChange>()
    private val progress = mutableListOf<Progress>()

    @Before
    fun setUp() { fx = FileFixture(folder) }

    private suspend fun transfer(vararg sources: Path, to: Path, move: Boolean = false, answer: ConflictChoice = ConflictChoice.KeepBoth): TransferOutcome =
        fx.operator.transfer(
            TransferRequest(sources.map { it.toString() }, to.toString(), move),
            ask = { asked += it; answer }, onProgress = { progress += it }, onChange = { changes += it },
        )

    private fun done(outcome: TransferOutcome) = (outcome as TransferOutcome.Finished).summary

    @Test
    fun `copying keeps the source, the content and the date`() = runBlocking {
        val source = fx.file(fx.phone.resolve("a.txt"), "isi")
        Files.setLastModifiedTime(source, FileTime.fromMillis(1_000_000))
        val target = Files.createDirectory(fx.phone.resolve("Dokumen"))
        assertEquals(Summary(done = 1), done(transfer(source, to = target)))
        assertEquals("isi", String(Files.readAllBytes(target.resolve("a.txt"))))
        assertEquals(1_000_000L, Files.getLastModifiedTime(target.resolve("a.txt")).toMillis())
        assertTrue(Files.exists(source))
        assertEquals(listOf(PathChange(null, target.resolve("a.txt").toString())), changes)
        assertEquals(Progress(3, 3, 1, 1, "a.txt"), progress.last())
    }

    @Test // TESTING 1
    fun `keep both numbers the new name before the extension`() = runBlocking {
        val target = Files.createDirectory(fx.phone.resolve("t"))
        for (name in listOf("a.txt", "arsip.tar.gz", "Film (2019).mkv", ".nomedia", "tanpa ekstensi")) fx.file(target.resolve(name), "lama")
        fun next(name: String) = fx.phone.relativize(freeName(target, name, isDirectory = false)).fileName.toString()
        assertEquals("a (1).txt", next("a.txt"))
        fx.file(target.resolve("a (1).txt"), "lama juga")
        assertEquals("a (2).txt", next("a.txt"))
        assertEquals("arsip (1).tar.gz", next("arsip.tar.gz"))
        assertEquals("Film (2019) (1).mkv", next("Film (2019).mkv"))
        assertEquals(".nomedia (1)", next(".nomedia"))
        assertEquals("tanpa ekstensi (1)", next("tanpa ekstensi"))
        Files.createDirectory(target.resolve("Versi 1.2"))
        assertEquals("Versi 1.2 (1)", freeName(target, "Versi 1.2", isDirectory = true).fileName.toString())
    }

    @Test
    fun `a name that would get too long is shortened, not refused`() {
        val name = "é".repeat(125) + ".txt" // 254 bytes, 255 is the limit
        val target = Files.createDirectory(fx.phone.resolve("t"))
        fx.file(target.resolve(name), "lama")
        val next = freeName(target, name, isDirectory = false).fileName.toString()
        assertTrue(next.toByteArray().size <= 255)
        assertTrue(next, next.endsWith(" (1).txt"))
    }

    @Test
    fun `each answer to a name conflict does what it says`() = runBlocking {
        val source = fx.file(fx.phone.resolve("a.txt"), "baru")
        val target = fx.phone.resolve("t")
        val old = fx.file(target.resolve("a.txt"), "lama")

        assertEquals(Summary(skipped = 1), done(transfer(source, to = target, answer = ConflictChoice.Skip)))
        assertEquals(mapOf("a.txt" to "lama"), fx.tree(target))

        assertEquals(Summary(done = 1), done(transfer(source, to = target, answer = ConflictChoice.KeepBoth)))
        assertEquals(mapOf("a.txt" to "lama", "a (1).txt" to "baru"), fx.tree(target))

        assertEquals(Summary(done = 1), done(transfer(source, to = target, answer = ConflictChoice.Replace)))
        assertEquals("baru", String(Files.readAllBytes(old)))
        val trashed = fx.rows.rows.value.single()
        assertEquals(old.toString(), trashed.originalPath) // the replaced file went to the Trash
        assertEquals("a.txt", asked.first().incoming.name)
        assertEquals(4L, asked.first().existing.size)
    }

    @Test
    fun `copying a file into its own folder makes a second copy without asking`() = runBlocking {
        val source = fx.file(fx.phone.resolve("a.txt"), "isi")
        assertEquals(Summary(done = 1), done(transfer(source, to = fx.phone, answer = ConflictChoice.Replace)))
        assertEquals(mapOf("a.txt" to "isi", "a (1).txt" to "isi"), fx.tree(fx.phone))
        assertEquals(emptyList<Conflict>(), asked)
    }

    @Test
    fun `moving into the same folder changes nothing`() = runBlocking {
        val source = fx.file(fx.phone.resolve("a.txt"), "isi")
        assertEquals(TransferOutcome.Rejected(TransferError.AlreadyThere), transfer(source, to = fx.phone, move = true))
        assertEquals(mapOf("a.txt" to "isi"), fx.tree(fx.phone))
    }

    @Test // TESTING 2, AC-04-1
    fun `cancelling halfway leaves the target as it was`() = runBlocking {
        val source = fx.file(fx.phone.resolve("besar.bin"), "x".repeat(3_000_000))
        val target = Files.createDirectory(fx.phone.resolve("t"))
        lateinit var job: Job
        fx.disk.onWrite = { if (it > 1_000_000) job.cancel() }
        job = launch { transfer(source, to = target) }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(emptyMap<String, String>(), fx.tree(target))
        assertEquals(emptyList<Path>(), fx.leftovers())
        assertTrue(Files.exists(source))
    }

    @Test
    fun `cancelling a folder copy removes the folders it left empty`() = runBlocking {
        val source = fx.phone.resolve("Album")
        fx.file(source.resolve("dalam/besar.bin"), "x".repeat(3_000_000))
        val target = Files.createDirectory(fx.phone.resolve("t"))
        lateinit var job: Job
        fx.disk.onWrite = { if (it > 1_000_000) job.cancel() }
        job = launch { transfer(source, to = target) }
        job.join()
        assertEquals(emptyMap<String, String>(), fx.tree(target))
    }

    @Test // TESTING 3, AC-04-4
    fun `a move to another volume that fails halfway keeps the source`() = runBlocking {
        val text = "x".repeat(2_000_000)
        val source = fx.file(fx.phone.resolve("besar.bin"), text)
        fx.disk.failAfter = 1_000_000
        val summary = done(transfer(source, to = fx.card, move = true))
        assertEquals(Summary(failed = listOf("besar.bin")), summary)
        assertEquals(text, String(Files.readAllBytes(source)))
        assertEquals(emptyMap<String, String>(), fx.tree(fx.card))
        assertEquals(emptyList<Path>(), fx.leftovers())
    }

    @Test // AC-04-4
    fun `a move to another volume copies everything, then removes the source`() = runBlocking {
        fx.file(fx.phone.resolve("Album/1.mp3"), "satu")
        fx.file(fx.phone.resolve("Album/bonus/2.mp3"), "dua")
        val before = fx.tree(fx.phone)
        assertEquals(Summary(done = 2), done(transfer(fx.phone.resolve("Album"), to = fx.card, move = true)))
        assertEquals(before, fx.tree(fx.card))
        assertEquals(emptyMap<String, String>(), fx.tree(fx.phone))
    }

    @Test
    fun `a file that failed to copy keeps its folder in a move`() = runBlocking {
        fx.file(fx.phone.resolve("Album/a.mp3"), "a".repeat(10))
        fx.file(fx.phone.resolve("Album/b.mp3"), "b".repeat(900_000))
        fx.disk.failAfter = 500_000
        val summary = done(transfer(fx.phone.resolve("Album"), to = fx.card, move = true))
        assertEquals(listOf("b.mp3"), summary.failed)
        assertEquals(setOf("Album/", "Album/b.mp3"), fx.tree(fx.phone).keys)
        assertEquals(setOf("Album/", "Album/a.mp3"), fx.tree(fx.card).keys)
    }

    @Test
    fun `moving within a volume needs no free space and writes nothing`() = runBlocking {
        val source = fx.file(fx.phone.resolve("besar.bin"), "x".repeat(100))
        val target = Files.createDirectory(fx.phone.resolve("t"))
        fx.disk.free = 0
        fx.disk.failAfter = 0
        assertEquals(Summary(done = 1), done(transfer(source, to = target, move = true)))
        assertEquals(setOf("t/", "t/besar.bin"), fx.tree(fx.phone).keys)
        assertEquals(listOf(PathChange(source.toString(), target.resolve("besar.bin").toString())), changes)
    }

    @Test // AC-04-2
    fun `not enough space is refused before anything is written`() = runBlocking {
        val source = fx.file(fx.phone.resolve("a.bin"), "x".repeat(1_000))
        fx.disk.free = 400
        assertEquals(TransferOutcome.Rejected(TransferError.NoSpace(missing = 600)), transfer(source, to = fx.card))
        assertEquals(emptyMap<String, String>(), fx.tree(fx.card))
    }

    @Test
    fun `a card that only reads is a source for copies and nothing else`() = runBlocking {
        val disk = Disk({ listOf(fx.phone.toString(), fx.card.toString()) }, { listOf(fx.card.toString()) })
        val operator = FileOperator(disk, TrashRepository(fx.rows, disk))
        suspend fun run(from: Path, to: Path, move: Boolean) = operator.transfer(TransferRequest(listOf(from.toString()), to.toString(), move), { ConflictChoice.Skip }, {}, {})
        val onCard = fx.file(fx.card.resolve("a.txt"), "a")
        val onPhone = fx.file(fx.phone.resolve("b.txt"), "b")
        assertEquals(TransferOutcome.Rejected(TransferError.ReadOnly), run(onPhone, fx.card, move = false))
        assertEquals(TransferOutcome.Rejected(TransferError.ReadOnly), run(onCard, fx.phone, move = true))
        assertEquals(TransferOutcome.Finished(Summary(done = 1)), run(onCard, fx.phone, move = false))
    }

    @Test // TESTING 4, AC-04-3
    fun `a folder cannot go into itself`() = runBlocking {
        fx.file(fx.phone.resolve("Album/bonus/1.mp3"), "satu")
        val album = fx.phone.resolve("Album")
        for (move in listOf(true, false)) for (target in listOf(album, album.resolve("bonus"))) {
            assertEquals(TransferOutcome.Rejected(TransferError.IntoItself), transfer(album, to = target, move = move))
        }
        // A sibling with a similar name is not "inside".
        val sibling = Files.createDirectory(fx.phone.resolve("Album 2"))
        assertEquals(Summary(done = 1), done(transfer(album, to = sibling)))
    }

    @Test
    fun `folders with the same name are merged and only files ask`() = runBlocking {
        fx.file(fx.phone.resolve("Album/1.mp3"), "baru")
        fx.file(fx.phone.resolve("Album/2.mp3"), "dua")
        fx.file(fx.card.resolve("Album/1.mp3"), "lama")
        assertEquals(Summary(done = 1, skipped = 1), done(transfer(fx.phone.resolve("Album"), to = fx.card, move = true, answer = ConflictChoice.Skip)))
        assertEquals(mapOf("Album/" to "", "Album/1.mp3" to "lama", "Album/2.mp3" to "dua"), fx.tree(fx.card))
        assertEquals(mapOf("Album/" to "", "Album/1.mp3" to "baru"), fx.tree(fx.phone)) // the skipped file is untouched
        assertEquals(1, asked.size)
    }

    @Test
    fun `a file never replaces a folder`() = runBlocking {
        val source = fx.file(fx.phone.resolve("x"), "file")
        fx.file(fx.card.resolve("x/dalam.txt"), "penting")
        assertEquals(Summary(done = 1), done(transfer(source, to = fx.card, answer = ConflictChoice.Replace)))
        assertEquals(mapOf("x/" to "", "x/dalam.txt" to "penting", "x (1)" to "file"), fx.tree(fx.card))
    }

    @Test
    fun `when the last step of a replace fails the old file is back`() = runBlocking {
        val source = fx.file(fx.phone.resolve("a.txt"), "baru")
        val old = fx.file(fx.phone.resolve("t/a.txt"), "lama")
        for (move in listOf(false, true)) {
            fx.disk.refuseRenameTo = null
            val target = old.parent
            // Refuse only the commit: the way back from the Trash uses the same name, so allow the second rename.
            var refused = false
            val disk = object : Disk({ listOf(fx.phone.toString()) }) {
                override fun rename(from: Path, to: Path) {
                    if (to == old && !refused) { refused = true; throw java.io.IOException("refused") }
                    super.rename(from, to)
                }
            }
            val trash = TrashRepository(fx.rows, disk, now = { 0 })
            val outcome = FileOperator(disk, trash).transfer(TransferRequest(listOf(source.toString()), target.toString(), move), { ConflictChoice.Replace }, {}, {})
            assertEquals(Summary(failed = listOf("a.txt")), done(outcome))
            assertEquals("lama", String(Files.readAllBytes(old)))
            assertEquals("baru", String(Files.readAllBytes(source)))
            assertEquals(0, fx.rows.rows.value.size)
        }
    }

    @Test
    fun `links are copied as links and never followed`() = runBlocking {
        fx.file(fx.phone.resolve("rahasia/penting.txt"), "x".repeat(1_000))
        fx.file(fx.phone.resolve("Album/1.mp3"), "satu")
        Files.createSymbolicLink(fx.phone.resolve("Album/jalan"), fx.phone.resolve("rahasia"))
        fx.disk.free = 500 // the target of the link must not count
        done(transfer(fx.phone.resolve("Album"), to = fx.card, move = true))
        assertTrue(Files.isSymbolicLink(fx.card.resolve("Album/jalan")))
        assertTrue(Files.exists(fx.phone.resolve("rahasia/penting.txt")))
    }

    @Test // TESTING 5, SECURITY 2
    fun `protected folders cannot be moved, renamed or deleted`() = runBlocking {
        for (name in listOf("Android", "Android/data", "Android/obb", ".RakTrash")) Files.createDirectories(fx.phone.resolve(name))
        for (path in listOf(fx.phone, fx.phone.resolve("Android"), fx.phone.resolve("android/DATA"), fx.phone.resolve("Android/obb"), fx.phone.resolve(".RakTrash"), fx.phone.resolve(".RakTrash/x"))) {
            assertEquals(path.toString(), TransferOutcome.Rejected(TransferError.Protected(path.fileName.toString())), transfer(path, to = fx.card, move = true))
            assertEquals(NameError.Protected, fx.operator.rename(path.toString(), "baru").errorOrNull())
            assertEquals(DeleteOutcome(failed = listOf(path.fileName.toString())), fx.trash.moveToTrash(listOf(path.toString())))
        }
        assertEquals(TransferOutcome.Rejected(TransferError.Protected(".RakTrash")), transfer(fx.file(fx.phone.resolve("a"), "a"), to = fx.phone.resolve(".RakTrash")))
        // Everything below them stays usable.
        fx.file(fx.phone.resolve("Android/media/foto.jpg"), "f")
        assertEquals(Summary(done = 1), done(transfer(fx.phone.resolve("Android/media"), to = fx.card, move = true)))
    }

    @Test
    fun `renaming checks the name first`() = runBlocking {
        val source = fx.file(fx.phone.resolve("a.txt"), "isi")
        fx.file(fx.phone.resolve("b.txt"), "lain")
        fun error(name: String) = runBlocking { fx.operator.rename(source.toString(), name).errorOrNull() }
        assertEquals(NameError.Empty, error("  "))
        assertEquals(NameError.Forbidden('/'), error("x/y"))
        assertEquals(NameError.Forbidden('?'), error("apa?"))
        assertEquals(NameError.Empty, error(".."))
        assertEquals(NameError.TooLong, error("x".repeat(256)))
        assertEquals(NameError.Taken, error("b.txt"))
        assertNull(error("c.txt"))
        assertEquals(mapOf("b.txt" to "lain", "c.txt" to "isi"), fx.tree(fx.phone))
    }

    @Test
    fun `creating a folder or text file never touches an existing one`() = runBlocking {
        assertNull(fx.operator.createFolder(fx.phone.toString(), " Resep ").errorOrNull())
        assertNull(fx.operator.createTextFile(fx.phone.resolve("Resep").toString(), "soto.txt").errorOrNull())
        assertEquals(NameError.Taken, fx.operator.createFolder(fx.phone.toString(), "Resep").errorOrNull())
        assertEquals(NameError.Taken, fx.operator.createTextFile(fx.phone.resolve("Resep").toString(), "soto.txt").errorOrNull())
        assertEquals(mapOf("Resep/" to "", "Resep/soto.txt" to ""), fx.tree(fx.phone))
    }

    @Test
    fun `parts left by a crash are cleaned`() = runBlocking {
        val part = fx.file(fx.phone.resolve(".RakTrash/parts/123.rakpart"), "setengah")
        fx.disk.clearParts()
        assertFalse(Files.exists(part))
    }

    private fun incoming(name: String, size: Long = 3) = FileEntry("drive:1", name, isDirectory = false, size, modifiedAt = 1_700_000_000_000)

    private suspend fun receive(name: String, answer: ConflictChoice = ConflictChoice.KeepBoth, write: suspend (File) -> Unit = { it.writeText("baru") }) =
        fx.operator.receive(fx.phone.toString(), incoming(name), { asked += it; answer }, { changes += it }, write)

    @Test
    fun `a file from elsewhere gets its name when it is complete`() = runBlocking {
        val path = receive("foto.jpg") { part ->
            part.writeText("ba")
            assertEquals(emptyMap<String, String>(), fx.tree(fx.phone))
            part.appendText("ru") // after the connection came back
        }
        assertEquals(mapOf("foto.jpg" to "baru"), fx.tree(fx.phone))
        assertEquals(1_700_000_000_000, File(path!!).lastModified())
        assertEquals(listOf(PathChange(null, path)), changes)
        assertEquals(emptyList<Conflict>(), asked)
    }

    @Test // PRD 7.2
    fun `a taken name asks as with a copy, and what is replaced goes to the Trash`() = runBlocking {
        fx.file(fx.phone.resolve("a.txt"), "lama")
        receive("a.txt", ConflictChoice.KeepBoth)
        assertNull(receive("a.txt", ConflictChoice.Skip) { error("must not be fetched") })
        assertEquals(mapOf("a.txt" to "lama", "a (1).txt" to "baru"), fx.tree(fx.phone))
        receive("a.txt", ConflictChoice.Replace)
        assertEquals("baru", fx.tree(fx.phone)["a.txt"])
        assertEquals(1, fx.rows.rows.value.size)
        assertEquals(3, asked.size)
    }

    @Test
    fun `a broken download leaves nothing behind`() = runBlocking {
        fx.file(fx.phone.resolve("a.txt"), "lama")
        assertThrows(IOException::class.java) { runBlocking { receive("a.txt", ConflictChoice.Replace) { it.writeText("ba"); throw IOException("putus") } } }
        assertEquals(mapOf("a.txt" to "lama"), fx.tree(fx.phone))
        assertEquals(emptyList<Path>(), fx.leftovers())
    }

    @Test
    fun `names that this phone cannot hold are made fit`() = runBlocking {
        receive("Nota 1/2: ya?.pdf")
        receive("..")
        receive("é".repeat(200) + ".jpg")
        val names = fx.tree(fx.phone).keys
        assertTrue("Nota 1_2_ ya_.pdf" in names && "_" in names)
        assertTrue(names.any { it.endsWith("é.jpg") && it.toByteArray().size <= MAX_NAME_BYTES })
    }

    @Test
    fun `a folder from elsewhere joins one of the same name`() = runBlocking {
        Files.createDirectory(fx.phone.resolve("Kuliah"))
        fx.file(fx.phone.resolve("Nota"), "sebuah file")
        assertEquals(fx.phone.resolve("Kuliah").toString(), fx.operator.receiveFolder(fx.phone.toString(), "Kuliah") { changes += it })
        assertEquals(fx.phone.resolve("Nota (1)").toString(), fx.operator.receiveFolder(fx.phone.toString(), "Nota") { changes += it })
        assertEquals(1, changes.size)
    }
}
