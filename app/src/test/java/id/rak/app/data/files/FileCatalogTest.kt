package id.rak.app.data.files

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileCatalogTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var fixture: FileFixture
    private lateinit var phone: File
    private val index = object : FileIndex {
        var rows: List<FileEntry>? = emptyList()
        var reads = 0
        var onRead: (() -> Unit)? = null
        override val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
        override fun read() = rows.also { reads++; onRead?.invoke() }
    }
    private val scope = CoroutineScope(Dispatchers.Default)
    private lateinit var catalog: FileCatalog

    @Before
    fun setUp() {
        fixture = FileFixture(folder)
        phone = fixture.phone.toFile()
        catalog = FileCatalog(index, fixture.disk, scope, quietMillis = 50)
    }

    @After
    fun stop() = scope.cancel()

    private fun file(path: String, text: String = "x") = phone.resolve(path).apply { parentFile!!.mkdirs(); writeText(text) }
    private fun row(path: String, size: Long = 5) = FileEntry("$phone/$path", path.substringAfterLast('/'), false, size, 1)
    private fun List<FileEntry>.shown() = map { it.path.removePrefix("$phone/") }.sorted()

    /** Waits until the catalog holds exactly these. */
    private suspend fun expect(vararg paths: String): List<FileEntry> {
        var last: List<FileEntry>? = null
        return try {
            withTimeout(5_000) { catalog.state.first { state -> last = state?.entries; last?.shown() == paths.sorted() }!!.entries }
        } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
            throw AssertionError("expected ${paths.sorted()}, got ${last?.shown()}")
        }
    }

    @Test
    fun `the disk corrects what the index does not know or no longer has`() = runBlocking {
        file("Music/a.mp3"); file("Music/baru.mp3"); file(".rahasia/b.txt"); file("$TRASH_DIR/x/c.txt"); file("Android/media/wa/d.jpg")
        index.rows = listOf(row("Music/a.mp3", size = 77), row("Music/hilang.mp3"), row("Lenyap/e.mp3"))
        val entries = expect("Android", "Android/media", "Android/media/wa", "Android/media/wa/d.jpg", "Music", "Music/a.mp3", "Music/baru.mp3", ".rahasia", ".rahasia/b.txt")
        assertEquals(77, entries.first { it.name == "a.mp3" }.size) // a known file is not read again
        assertEquals(1, entries.first { it.name == "baru.mp3" }.size)
    }

    @Test // AC-02-10
    fun `looking at a file again does not forget when it arrived`() = runBlocking {
        file("Download/a.pdf")
        index.rows = listOf(row("Download/a.pdf").copy(addedAt = 42))
        expect("Download", "Download/a.pdf")
        file("Download/a.pdf", "longer now")
        catalog.onPathsChanged(listOf(PathChange(null, "$phone/Download/a.pdf")))
        val again = withTimeout(5_000) { catalog.state.first { state -> state?.entries?.any { it.size == 10L } == true }!!.entries }
        assertEquals(42, again.first { it.name == "a.pdf" }.addedAt)
    }

    /** Android hides what it has not scanned yet, and a copy keeps its old date. */
    @Test // AC-02-10
    fun `the disk says when a file arrived that the index does not know`() = runBlocking {
        val before = System.currentTimeMillis()
        file("Download/lama.pdf").setLastModified(1_500_000_000_000)
        val found = expect("Download", "Download/lama.pdf").first { it.name == "lama.pdf" }
        assertEquals(1_500_000_000_000, found.modifiedAt)
        assertTrue("arrived ${found.addedAt}, copied $before", found.addedAt in before - 2_000..before + 20_000)
    }

    @Test // AC-02-10
    fun `another name or another folder does not make a file new`() = runBlocking {
        file("Download/a.pdf"); file("Foto/Liburan/b.jpg")
        index.rows = listOf(row("Download/a.pdf").copy(addedAt = 42), row("Foto/Liburan/b.jpg").copy(addedAt = 43))
        expect("Download", "Download/a.pdf", "Foto", "Foto/Liburan", "Foto/Liburan/b.jpg")
        assertTrue(phone.resolve("Download/a.pdf").renameTo(phone.resolve("Download/z.pdf")))
        assertTrue(phone.resolve("Foto").renameTo(phone.resolve("Gambar")))
        catalog.onPathsChanged(listOf(PathChange("$phone/Download/a.pdf", "$phone/Download/z.pdf"), PathChange("$phone/Foto", "$phone/Gambar")))
        val moved = expect("Download", "Download/z.pdf", "Gambar", "Gambar/Liburan", "Gambar/Liburan/b.jpg").associate { it.name to it.addedAt }
        assertEquals(42L, moved["z.pdf"])
        assertEquals(43L, moved["b.jpg"])
        // Android's table still has the old names for a while.
        index.changes.emit(Unit)
        withTimeout(5_000) { catalog.state.first { index.reads > 1 } }
        delay(300)
        assertEquals(42L, catalog.state.value!!.entries.first { it.name == "z.pdf" }.addedAt)
    }

    @Test
    fun `without an index the disk alone is enough, an SD card included`() = runBlocking {
        index.rows = null
        file("a.txt")
        fixture.card.resolve("b.txt").toFile().writeText("x")
        val all = withTimeout(5_000) { catalog.state.first { it?.entries?.size == 2 }!!.entries }
        assertEquals(setOf("a.txt", "b.txt"), all.map { it.name }.toSet())
    }

    @Test
    fun `what utiefile changes shows at once, whatever the index says`() = runBlocking {
        file("Foto/a.jpg"); file("Foto/b.jpg")
        index.rows = listOf(row("Foto/a.jpg"), row("Foto/b.jpg"))
        val watching = launch { catalog.state.collect { } }
        expect("Foto", "Foto/a.jpg", "Foto/b.jpg")
        Files.move(phone.resolve("Foto").toPath(), phone.resolve("Gambar").toPath())
        catalog.onPathsChanged(listOf(PathChange("$phone/Foto", "$phone/Gambar")))
        expect("Gambar", "Gambar/a.jpg", "Gambar/b.jpg")
        phone.resolve("Gambar/a.jpg").delete()
        catalog.onPathsChanged(listOf(PathChange("$phone/Gambar/a.jpg", null)))
        expect("Gambar", "Gambar/b.jpg")
        // The index is read again before Android's scanner is through: the old rows must not come back.
        val reads = index.reads
        index.changes.emit(Unit)
        while (index.reads == reads) kotlinx.coroutines.delay(10)
        kotlinx.coroutines.delay(100)
        expect("Gambar", "Gambar/b.jpg")
        watching.cancel()
    }

    @Test
    fun `files of other apps arrive through the index, and what only the disk knew stays`() = runBlocking {
        file("a.txt"); file("cuma di disk.txt")
        index.rows = listOf(row("a.txt"))
        val watching = launch { catalog.state.collect { } }
        expect("a.txt", "cuma di disk.txt")
        file("Download/unduhan.pdf")
        index.rows = listOf(row("a.txt"), row("Download/unduhan.pdf"))
        index.changes.emit(Unit)
        expect("a.txt", "cuma di disk.txt", "Download/unduhan.pdf")
        watching.cancel()
    }

    @Test
    fun `what happens during the first look at the index is not missed`() = runBlocking {
        catalog = FileCatalog(index, fixture.disk, scope, Dispatchers.Default.limitedParallelism(1), quietMillis = 50)
        file("a.txt")
        index.rows = listOf(row("a.txt"))
        index.onRead = {
            index.onRead = null
            index.rows = listOf(row("a.txt"), row("baru saja.txt"))
            index.changes.tryEmit(Unit)
        }
        val watching = launch { catalog.state.collect { } }
        expect("a.txt", "baru saja.txt")
        watching.cancel()
    }
}
