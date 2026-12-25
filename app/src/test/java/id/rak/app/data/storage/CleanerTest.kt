package id.rak.app.data.storage

import id.rak.app.data.files.Catalog
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.entryOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CleanerTest {
    @get:Rule val folder = TemporaryFolder()
    private val catalog = MutableStateFlow<Catalog?>(null)
    private val scope = CoroutineScope(Dispatchers.Default)
    private val cleaner = Cleaner(catalog, JunkScanner { false }, scope)

    @After fun stop() = scope.cancel()

    private fun file(name: String, size: Int) = entryOf(File(folder.root, name).apply { writeBytes(ByteArray(size)) }.toPath())
    private suspend fun report(until: (JunkReport) -> Boolean) = withTimeout(5_000) { cleaner.report.first { it != null && until(it) }!! }

    @Test
    fun `duplicates come after the scan, and a group ends when one file is left`() = runBlocking {
        val files = listOf(file("a", 5_000), file("b", 5_000), file("c", 5_000), file("lain", 10))
        catalog.value = Catalog(files)
        assertNull(report { true }.duplicates)
        assertEquals(Scan.Idle, cleaner.scan.value)
        cleaner.start()
        assertEquals(3, report { it.duplicates != null }.duplicates!!.single().size)
        withTimeout(5_000) { cleaner.scan.first { it == Scan.Done } }
        catalog.value = Catalog(files - files[0])
        assertEquals(5_000, report { it.duplicates!!.firstOrNull()?.size == 2 }.freeable)
        // Changed since: no longer known to be the same.
        catalog.value = Catalog(listOf(files[1], files[2].copy(modifiedAt = 1)))
        assertEquals(emptyList<List<FileEntry>>(), report { it.duplicates!!.isEmpty() }.duplicates)
    }

    @Test
    fun `stopping keeps no half result`() = runBlocking {
        val files = List(300) { file("f$it", 70_000) }
        catalog.value = Catalog(files)
        cleaner.start()
        withTimeout(5_000) { cleaner.scan.first { it is Scan.Running } }
        cleaner.stop()
        withTimeout(5_000) { cleaner.scan.first { it == Scan.Idle } }
        assertNull(report { true }.duplicates)
    }
}
