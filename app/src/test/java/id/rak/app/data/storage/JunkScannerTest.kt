package id.rak.app.data.storage

import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.entryOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class JunkScannerTest {
    @get:Rule val folder = TemporaryFolder()

    private fun file(name: String, content: ByteArray, at: Long = 1_000): FileEntry {
        val file = File(folder.root, name).apply { parentFile!!.mkdirs(); writeBytes(content); setLastModified(at) }
        return entryOf(file.toPath())
    }
    private fun big(change: Int? = null) = ByteArray(200_000) { (it % 251).toByte() }.also { bytes -> change?.let { bytes[it] = 77 } }
    private val scanner = JunkScanner { path -> path.endsWith("lama.apk") }

    @Test // AC-09-1
    fun `only files with the same size and the same content are duplicates, the oldest first`() = runBlocking {
        val copies = listOf(file("b/salinan.jpg", big(), at = 9_000), file("a/asli.jpg", big(), at = 2_000))
        val files = copies + file("lain.jpg", big(change = 5)) + file("ujungnya lain.jpg", big(change = 199_999)) + file("pendek.jpg", ByteArray(10)) + file("kosong", ByteArray(0)) + file("kosong2", ByteArray(0))
        assertEquals(listOf(listOf("asli.jpg", "salinan.jpg")), scanner.duplicates(files).map { group -> group.map { it.name } })
    }

    @Test
    fun `groups come with the most to win first`() = runBlocking {
        val files = List(3) { file("kecil $it", ByteArray(1_000)) } + List(2) { file("besar $it", big()) }
        assertEquals(listOf(200_000L, 1_000L), scanner.duplicates(files).map { it.first().size })
    }

    @Test
    fun `a file that vanishes or cannot be read is no duplicate`() = runBlocking {
        val files = listOf(file("a", big()), file("b", big()))
        File(files[0].path).delete()
        assertTrue(scanner.duplicates(files).isEmpty())
    }

    @Test
    fun `scanning can be stopped`() = runBlocking {
        val files = List(40) { file("sama $it", big()) }
        var seen = 0
        lateinit var job: Job
        job = launch { scanner.duplicates(files) { if (++seen == 3) job.cancel() } }
        job.join()
        assertTrue("$seen", job.isCancelled && seen < 40)
    }

    @Test
    fun `large files, outdated installers and hidden files`() = runBlocking {
        fun entry(name: String, size: Long) = FileEntry("/s/$name", name.substringAfterLast('/'), false, size, 0)
        val found = scanner.quick(listOf(entry("film.mkv", 200_000_001), entry("batas.mkv", 200_000_000), entry("besar.mkv", 900_000_000), entry("lama.apk", 10), entry("baru.apk", 10), entry(".cache/x", 999_000_000)))
        assertEquals(listOf("besar.mkv", "film.mkv"), found.large.map { it.name })
        assertEquals(listOf("lama.apk"), found.installers.map { it.name })
    }

    @Test
    fun `what can be freed counts every file once and keeps one of each duplicate`() {
        fun entry(name: String, size: Long) = FileEntry("/s/$name", name, false, size, 0)
        val a = entry("a.mkv", 500); val b = entry("b.mkv", 500); val apk = entry("c.apk", 30)
        assertEquals(1_030, JunkReport(large = listOf(a, b), installers = listOf(apk), duplicates = listOf(listOf(a, b))).freeable)
        assertEquals(530, JunkReport(large = emptyList(), installers = listOf(apk), duplicates = listOf(listOf(a, b))).freeable)
    }

    @Test // AC-09-2
    fun `one of every group stays unselected`() {
        fun entry(name: String) = FileEntry("/s/$name", name, false, 1, 0)
        val groups = listOf(listOf(entry("a1"), entry("a2"), entry("a3")), listOf(entry("b1"), entry("b2")))
        assertEquals(setOf("/s/a2", "/s/a3"), groups.selectable(setOf("/s/a2"), "/s/a3"))
        assertEquals(setOf("/s/a2", "/s/a3"), groups.selectable(setOf("/s/a2", "/s/a3"), "/s/a1"))
        assertEquals(setOf("/s/a2"), groups.selectable(setOf("/s/a2", "/s/a3"), "/s/a3"))
        assertEquals(setOf("/s/a2", "/s/a3", "/s/b2"), groups.allCopies())
    }
}
