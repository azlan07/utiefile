package id.rak.app.ui.search

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import id.rak.app.MusicSamples
import id.rak.app.data.files.Catalog
import id.rak.app.data.files.FileEntry
import id.rak.app.data.prefs.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** FR-06. RobolectricTestRunner because the samples use Android's classes. */
@RunWith(RobolectricTestRunner::class)
class SearchViewModelTest {
    @get:Rule val folder = TemporaryFolder()
    private val settings = SettingsRepository(PreferenceDataStoreFactory.create { folder.root.resolve("s.preferences_pb") })
    private val songs = MusicSamples.songs
    private fun file(path: String, isDirectory: Boolean = false) = FileEntry(path, path.substringAfterLast('/'), isDirectory, 10, 0)
    private val catalog = MutableStateFlow<Catalog?>(
        Catalog(listOf(file(songs[0].path), file("/hp/Kaset.jpg"), file("/hp/Kaset", isDirectory = true), file("/hp/Kaset/daftar kaset.pdf"), file("/hp/.kaset.txt"), file("/hp/lain.txt"))),
    )
    private val search = SearchViewModel(catalog, flowOf(songs), settings)

    @Before fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun reset() = Dispatchers.resetMain()

    private suspend fun result(text: String, until: (SearchUiState) -> Boolean = { true }): SearchUiState {
        search.type(text)
        return withTimeout(5_000) { search.state.first { it.text == text && until(it) } }
    }
    private val SearchUiState.names get() = files.map { it.name }

    @Test
    fun `songs are found by title, artist, album and file name`() = runBlocking {
        assertEquals(listOf("Kaset Biru"), result("kaset").songs.map { it.title })
        assertTrue(result("pesisir").songs.isNotEmpty())
        assertTrue(result("GARAM").songs.isNotEmpty())
        assertEquals("nothing for blanks", SearchUiState(), withTimeout(5_000) { search.type("  "); search.state.first { it.text.isEmpty() } })
    }

    @Test
    fun `files and folders are found, hidden ones only when they are shown`() = runBlocking {
        assertEquals(setOf("Kaset.jpg", "Kaset", "daftar kaset.pdf"), result("kaset").names.toSet())
        settings.setShowHidden(true)
        assertTrue(".kaset.txt" in result("kaset") { it.files.size > 3 }.names)
    }

    @Test
    fun `a filter leaves one kind, a song is never listed twice`() = runBlocking {
        val title = songs[0].path.substringAfterLast('/').substringBeforeLast('.')
        assertEquals(emptyList<String>(), result(title) { it.songs.isNotEmpty() }.names)
        search.filterBy(SearchFilter.Photos)
        val photos = result("kaset") { it.songs.isEmpty() && it.files.size == 1 }
        assertEquals(listOf("Kaset.jpg"), photos.names)
        search.filterBy(SearchFilter.Music)
        assertEquals(listOf("Kaset Biru"), result("kaset") { it.files.isEmpty() }.songs.map { it.title })
    }

    @Test
    fun `while the files are still being listed songs are there already`() = runBlocking {
        catalog.value = null
        val early = result("kaset")
        assertTrue(early.searching)
        assertEquals(1, early.songs.size)
    }
}
