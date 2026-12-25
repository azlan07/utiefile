package id.rak.app.data.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileSearchTest {
    private fun file(path: String, at: Long = 0) = FileEntry(path, path.substringAfterLast('/'), false, 1, at)
    private fun search(text: String, vararg paths: String) = FileSearch(paths.map { file(it) }).find(text).map { it.name }

    @Test // TESTING 8
    fun `accents and capitals make no difference`() {
        assertEquals(listOf("Édith Piaf.txt"), search("edith", "/a/Édith Piaf.txt", "/a/lain.txt"))
        assertEquals(listOf("cafe.txt"), search("CAFÉ", "/a/cafe.txt"))
    }

    @Test
    fun `all words must be in the name, in any order`() = assertEquals(listOf("laporan akhir 2025.pdf"), search("2025 laporan", "/a/laporan akhir 2025.pdf", "/a/laporan 2024.pdf"))

    @Test
    fun `names that begin with the words come first, then words that begin with them, newest first`() {
        val files = listOf(file("/a/daftar undangan.txt", 9), file("/a/xundang.txt", 99), file("/a/undangan lama.txt", 1), file("/a/undangan baru.txt", 5))
        assertEquals(listOf("undangan baru.txt", "undangan lama.txt", "daftar undangan.txt", "xundang.txt"), FileSearch(files).find("undang").map { it.name })
    }

    @Test
    fun `nothing typed finds nothing`() = assertEquals(emptyList<String>(), search("  ", "/a/b.txt"))

    @Test // AC-06-1
    fun `50000 files are searched well within 300 ms`() {
        val files = List(50_000) { file("/storage/emulated/0/Folder ${it % 300}/Bérkas nomor $it.${if (it % 3 == 0) "jpg" else "pdf"}", it.toLong()) }
        val search = FileSearch(files)
        search.find("berkas") // the first one may warm up
        val start = System.nanoTime()
        val found = search.find("berkas 4999")
        val millis = (System.nanoTime() - start) / 1_000_000
        assertEquals("Bérkas nomor 49999.jpg", found.first().name.replace("pdf", "jpg"))
        assertTrue("$millis ms", millis < 300)
    }
}
