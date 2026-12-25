package id.rak.app.data.storage

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import id.rak.app.core.FileKind
import id.rak.app.data.db.TrashEntity
import id.rak.app.data.files.Catalog
import id.rak.app.data.files.FileEntry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UsageRepositoryTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `the last count is there at once, the new one follows`() = runBlocking {
        val store = PreferenceDataStoreFactory.create { folder.root.resolve("usage.preferences_pb") }
        fun usage(catalog: Flow<Catalog?>, trash: List<TrashEntity>) = UsageRepository(catalog, flowOf(trash), store, "/hp").readable
        fun photo(path: String, size: Long) = FileEntry(path, path.substringAfterLast('/'), false, size, 0)

        val files = MutableStateFlow<Catalog?>(null)
        assertNull("nothing is known yet", usage(files, emptyList()).first())
        files.value = Catalog(listOf(photo("/hp/a.jpg", 700), photo("/sd/b.jpg", 9_000)))
        val trash = listOf(TrashEntity("1", "/hp/x", "/hp", 50, false, 1), TrashEntity("2", "/sd/y", "/sd", 9_000, false, 1))
        val counted = withTimeout(5_000) { usage(files, trash).first { it?.get(FileKind.Photo) == 700L }!! }
        assertEquals("only what lies in the phone itself", 50L, counted[FileKind.Other])

        val home = launch { usage(files, trash).collect { } } // the home screen looks on for a while
        withTimeout(5_000) { while (usage(MutableStateFlow(null), emptyList()).first() != counted) delay(10) }
        home.cancel()
    }
}
