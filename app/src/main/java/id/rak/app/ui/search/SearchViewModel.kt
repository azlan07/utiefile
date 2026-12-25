package id.rak.app.ui.search

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.R
import id.rak.app.core.FileKind
import id.rak.app.core.foldForSearch
import id.rak.app.data.db.SongEntity
import id.rak.app.data.files.Catalog
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.FileSearch
import id.rak.app.data.files.wordsOf
import id.rak.app.data.prefs.SettingsRepository
import id.rak.app.data.storage.isTuckedAway
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

enum class SearchFilter(@param:StringRes val label: Int, val kind: FileKind?) {
    All(R.string.search_all, null),
    Music(R.string.kind_audio, FileKind.Audio),
    Photos(R.string.kind_photo, FileKind.Photo),
    Documents(R.string.kind_document, FileKind.Document),
}

/** [text] is what these results belong to. [searching] is true while the files are still being listed. */
@Immutable
data class SearchUiState(val text: String = "", val songs: List<SongEntity> = emptyList(), val files: List<FileEntry> = emptyList(), val searching: Boolean = false)

class SearchViewModel(
    catalog: Flow<Catalog?>, songs: Flow<List<SongEntity>>, settings: SettingsRepository, start: SearchFilter = SearchFilter.All, worker: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val _text = MutableStateFlow("")
    private val _filter = MutableStateFlow(start)
    val text: StateFlow<String> = _text
    val filter: StateFlow<SearchFilter> = _filter

    private val files = combine(catalog, settings.settings.map { it.showHidden }.distinctUntilChanged()) { files, showHidden ->
        files?.let { FileSearch(if (showHidden) it.entries else it.entries.filterNot(FileEntry::isTuckedAway)) }
    }

    @OptIn(FlowPreview::class)
    val state: StateFlow<SearchUiState> = combine(_text.debounce { if (it.isBlank()) 0 else TYPING_MILLIS }, _filter, files, songs) { text, filter, files, songs ->
        if (text.isBlank()) return@combine SearchUiState()
        val heard = if (filter.kind == null || filter.kind == FileKind.Audio) songs.matching(text) else emptyList()
        val listed = heard.mapTo(HashSet()) { it.path } // a song is shown once, with its title
        val found = files?.find(text).orEmpty().filter { (filter.kind == null || !it.isDirectory && it.kind == filter.kind) && it.path !in listed }
        SearchUiState(text, heard, found, searching = files == null)
    }.flowOn(worker).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun type(text: String) { _text.value = text }

    fun filterBy(filter: SearchFilter) { _filter.value = filter }

    private companion object {
        const val TYPING_MILLIS = 150L
    }
}

/** By title, artist, album or file name. Titles that begin with the text come first. */
internal fun List<SongEntity>.matching(text: String): List<SongEntity> {
    val words = wordsOf(text)
    if (words.isEmpty()) return emptyList()
    val hits = filter { song -> words.all { it in song.searchKey } }
    val start = words.joinToString(" ")
    return hits.sortedBy { if (foldForSearch(it.title).startsWith(start)) 0 else 1 }
}
