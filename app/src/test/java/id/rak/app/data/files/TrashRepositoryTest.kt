package id.rak.app.data.files

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files

class TrashRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var fx: FileFixture
    private val day = 24 * 60 * 60 * 1000L

    @Before
    fun setUp() { fx = FileFixture(folder) }

    private fun trash(vararg names: String) = runBlocking { fx.trash.moveToTrash(names.map { fx.phone.resolve(it).toString() }) }

    @Test // TESTING 6
    fun `deleting and restoring brings back exactly the same`() = runBlocking {
        fx.file(fx.phone.resolve("Album/1.mp3"), "satu")
        fx.file(fx.phone.resolve("Album/bonus/2.mp3"), "dua")
        fx.file(fx.phone.resolve("a.txt"), "isi")
        val before = fx.tree(fx.phone)
        val deleted = trash("Album", "a.txt")
        assertEquals(2, deleted.ids.size)
        assertEquals(emptyMap<String, String>(), fx.tree(fx.phone))
        assertEquals(setOf(7L, 3L), fx.rows.rows.value.map { it.sizeBytes }.toSet())
        assertTrue(Files.exists(fx.phone.resolve(".RakTrash/.nomedia")))
        fx.trash.restore(deleted.ids)
        assertEquals(before, fx.tree(fx.phone))
        assertEquals(0, fx.rows.rows.value.size)
        assertEquals(listOf(".nomedia"), fx.phone.resolve(".RakTrash").toFile().list()!!.toList())
    }

    @Test // AC-05-1
    fun `the original folder is made again when it is gone`() = runBlocking {
        fx.file(fx.phone.resolve("Dokumen/2026/a.txt"), "isi")
        val ids = trash("Dokumen/2026/a.txt").ids
        Files.delete(fx.phone.resolve("Dokumen/2026"))
        Files.delete(fx.phone.resolve("Dokumen"))
        assertEquals(listOf(fx.phone.resolve("Dokumen/2026/a.txt").toString()), fx.trash.restore(ids).restored)
        assertEquals("isi", fx.tree(fx.phone)["Dokumen/2026/a.txt"])
    }

    @Test // AC-05-3
    fun `restoring onto a taken name keeps both`() = runBlocking {
        fx.file(fx.phone.resolve("a.txt"), "lama")
        val ids = trash("a.txt").ids
        fx.file(fx.phone.resolve("a.txt"), "baru")
        fx.trash.restore(ids)
        assertEquals(mapOf("a.txt" to "baru", "a (1).txt" to "lama"), fx.tree(fx.phone))
    }

    @Test // TESTING 6, AC-05-2
    fun `only files older than 30 days are removed`() = runBlocking {
        fx.file(fx.phone.resolve("tua.txt"), "tua")
        fx.file(fx.phone.resolve("muda.txt"), "muda")
        val start = fx.now
        trash("tua.txt")
        fx.now = start + 2 * day
        trash("muda.txt")
        fx.now = start + 31 * day
        fx.trash.cleanUp()
        assertEquals(listOf("muda.txt"), fx.rows.rows.value.map { it.originalPath.substringAfterLast('/') })
        assertEquals(2, fx.phone.resolve(".RakTrash").toFile().list()!!.size) // .nomedia and muda.txt
    }

    @Test // DATABASE invariant 4
    fun `a file that cannot move leaves no record`() = runBlocking {
        val outcome = trash("tidak ada.txt")
        assertEquals(DeleteOutcome(failed = listOf("tidak ada.txt")), outcome)
        assertEquals(0, fx.rows.rows.value.size)
    }

    @Test
    fun `files survive losing the database`() = runBlocking {
        fx.file(fx.phone.resolve("a.txt"), "isi")
        trash("a.txt")
        fx.rows.rows.value = emptyList() // for example after reinstalling the app
        fx.trash.cleanUp()
        val found = fx.rows.rows.value.single()
        assertEquals(fx.phone.resolve("a.txt").toString(), found.originalPath)
        fx.trash.restore(listOf(found.id))
        assertEquals(mapOf("a.txt" to "isi"), fx.tree(fx.phone))
    }

    @Test
    fun `records without a file go away, but not while their card is out`() = runBlocking {
        fx.file(fx.phone.resolve("a.txt"), "isi")
        fx.file(fx.card.resolve("b.txt"), "isi")
        fx.trash.moveToTrash(listOf(fx.phone.resolve("a.txt").toString(), fx.card.resolve("b.txt").toString()))
        fx.phone.resolve(".RakTrash").toFile().deleteRecursively()
        fx.card.toFile().renameTo(fx.card.resolveSibling("dicabut").toFile())
        fx.trash.cleanUp()
        assertEquals(listOf("b.txt"), fx.rows.rows.value.map { it.originalPath.substringAfterLast('/') })
    }

    @Test
    fun `emptying removes everything, links included, without touching their targets`() = runBlocking {
        fx.file(fx.phone.resolve("penting/x.txt"), "penting")
        fx.file(fx.phone.resolve("Album/1.mp3"), "satu")
        Files.createSymbolicLink(fx.phone.resolve("Album/jalan"), fx.phone.resolve("penting"))
        trash("Album")
        fx.trash.deleteForever(fx.rows.rows.value.map { it.id })
        assertEquals(0, fx.rows.rows.value.size)
        assertEquals(mapOf("penting/" to "", "penting/x.txt" to "penting"), fx.tree(fx.phone))
        assertFalse(fx.phone.resolve(".RakTrash").toFile().list()!!.any { it != ".nomedia" })
    }
}
