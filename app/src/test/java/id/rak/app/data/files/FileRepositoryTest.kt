package id.rak.app.data.files

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.system.measureTimeMillis

class FileRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val repository = FileRepository()
    private val root get() = folder.root

    private fun entries(path: String = root.path) = runBlocking { repository.list(path) as Listing.Ready }.entries

    @Test
    fun `lists files and folders with their details`() {
        root.resolve("Musik").mkdir()
        root.resolve("catatan.txt").apply { writeText("halo"); setLastModified(1_000_000) }
        val byName = entries().associateBy { it.name }
        assertEquals(setOf("Musik", "catatan.txt"), byName.keys)
        assertTrue(byName.getValue("Musik").isDirectory)
        val file = byName.getValue("catatan.txt")
        assertEquals(4L, file.size)
        assertEquals(1_000_000L, file.modifiedAt)
        assertEquals("txt", file.extension)
        assertEquals(root.resolve("catatan.txt").path, file.path)
    }

    @Test
    fun `a folder that is gone is not the same as an empty one`() {
        assertEquals(emptyList<FileEntry>(), entries())
        assertEquals(Listing.Missing, runBlocking { repository.list(root.path + "/hilang") })
        root.resolve("file").writeText("x")
        assertEquals(Listing.Missing, runBlocking { repository.list(root.path + "/file") })
    }

    @Test
    fun `utiefile's own Trash folder never shows up`() {
        root.resolve(".RakTrash").mkdir()
        root.resolve(".nomedia").createNewFile()
        assertEquals(listOf(".nomedia"), entries().map { it.name })
    }

    @Test
    fun `folders come first in every order, names are natural`() {
        fun entry(name: String, dir: Boolean = false, size: Long = 0, at: Long = 0) = FileEntry("/x/$name", name, dir, size, at)
        val all = listOf(entry("b10.txt", size = 5, at = 3), entry("b2.txt", size = 9, at = 1), entry("a.zip", size = 1, at = 2), entry("Zeta", dir = true), entry("alfa", dir = true))
        fun names(by: SortBy, descending: Boolean) = all.sortedFor(FolderView(by, descending)).map { it.name }
        assertEquals(listOf("alfa", "Zeta", "a.zip", "b2.txt", "b10.txt"), names(SortBy.Name, false))
        assertEquals(listOf("Zeta", "alfa", "b10.txt", "b2.txt", "a.zip"), names(SortBy.Name, true))
        assertEquals(listOf("alfa", "Zeta", "b2.txt", "b10.txt", "a.zip"), names(SortBy.Size, true))
        assertEquals(listOf("alfa", "Zeta", "b10.txt", "a.zip", "b2.txt"), names(SortBy.Date, true))
        assertEquals(listOf("alfa", "Zeta", "b2.txt", "b10.txt", "a.zip"), names(SortBy.Type, false))
    }

    @Test
    fun `counts what a folder shows`() = runBlocking {
        root.resolve("a").createNewFile()
        root.resolve(".b").createNewFile()
        assertEquals(1, repository.childCount(root.path, showHidden = false))
        assertEquals(2, repository.childCount(root.path, showHidden = true))
        assertNull(repository.childCount(root.path + "/hilang", showHidden = true))
    }

    @Test
    fun `5000 files load within half a second`() {
        repeat(5_000) { root.resolve("file$it.txt").createNewFile() }
        entries() // warm up
        val time = measureTimeMillis { assertEquals(5_000, entries().sortedFor(FolderView()).size) }
        assertTrue("took $time ms", time <= 500)
    }
}
