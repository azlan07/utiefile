package id.rak.app.data.files

import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ViewCacheTest {
    @get:Rule val folder = TemporaryFolder()
    private val cache by lazy { ViewCache(folder.root.resolve("view"), limitBytes = 100) }

    private suspend fun fetch(id: String, bytes: Int, age: Long = 0): File {
        val copy = cache.place(id, 1, "$id.txt")
        cache.fetch(copy, bytes.toLong()) { it.writeBytes(ByteArray(bytes)) }
        copy.parentFile!!.setLastModified(System.currentTimeMillis() - age)
        return copy
    }

    @Test
    fun `the oldest copies go when a new one needs the room`() = runTest {
        val old = fetch("a", 40, age = 20_000)
        val newer = fetch("b", 40, age = 10_000)
        val newest = fetch("c", 50)
        assertEquals(listOf(false, true, true), listOf(old, newer, newest).map { it.exists() })
    }

    @Test
    fun `half a file is no copy, and another version is another copy`() = runTest {
        val copy = cache.place("a", 1, "a.txt")
        val failure = runCatching { cache.fetch(copy, 5) { it.writeText("ha"); throw IOException() } }
        assertTrue(failure.isFailure)
        assertFalse(copy.exists())
        assertFalse(copy == cache.place("a", 2, "a.txt"))
    }

    @Test
    fun `a name cannot lead out of the cache`() {
        val copy = cache.place("a", 1, "../../../x.txt")
        assertEquals(folder.root.resolve("view/a-1"), copy.parentFile!!.canonicalFile.let { File(it.path) })
    }

    @Test
    fun `clearing leaves nothing`() = runTest {
        val copy = fetch("a", 1)
        cache.clear()
        assertFalse(copy.exists())
    }
}
