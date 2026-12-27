package id.rak.app.ui.files

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.R
import id.rak.app.core.FileKind
import id.rak.app.core.Formatters
import id.rak.app.data.files.Catalog
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.FolderView
import id.rak.app.data.files.FolderViews
import id.rak.app.data.files.SortBy
import id.rak.app.data.files.sortedFor
import id.rak.app.data.prefs.SettingsRepository
import id.rak.app.data.storage.JunkReport
import id.rak.app.data.storage.isTuckedAway
import id.rak.app.ui.components.UiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val newest = FolderView(SortBy.Date, descending = true)
private val largest = FolderView(SortBy.Size, descending = true)

/** Lists put together from the whole phone instead of from one folder. [view] is how they start out. */
enum class FileGroup(@param:StringRes val title: Int, val view: FolderView, val kind: FileKind? = null) {
    Photos(R.string.kind_photo, newest.copy(grid = true), FileKind.Photo),
    Videos(R.string.kind_video, newest.copy(grid = true), FileKind.Video),
    Documents(R.string.kind_document, newest, FileKind.Document),
    Others(R.string.kind_other, newest, FileKind.Other),
    Pdfs(R.string.kind_pdf, newest),
    Large(R.string.clean_large, largest),
    Installers(R.string.clean_installers, largest);

    companion object {
        /** Null for kinds that have a place of their own. */
        fun of(kind: FileKind) = entries.firstOrNull { it.kind == kind }
    }
}

private val FileEntry.isPdf get() = !isDirectory && extension == "pdf"

/** How many files the list of [FileGroup.Pdfs] shows. Null while nobody knows yet. */
fun pdfCount(catalog: Flow<Catalog?>, settings: SettingsRepository): Flow<Int?> =
    combine(catalog, settings.settings.map { it.showHidden }.distinctUntilChanged()) { files, showHidden -> files?.entries?.count { it.isPdf && (showHidden || !it.isTuckedAway) } }
        .distinctUntilChanged().flowOn(Dispatchers.Default)

/** A [FileGroup] in the clothes of a folder, so that it can be shown, sorted and selected in the same way. */
class FileGroupViewModel(
    private val group: FileGroup, catalog: Flow<Catalog?>, report: Flow<JunkReport?>, private val folderViews: FolderViews, private val settings: SettingsRepository,
) : ViewModel() {
    private val key = "group:${group.name}" // no path starts like this
    private val start = FilesUiState(listOf(Crumb(key, "", UiText(group.title))), emptyList(), group.view, summary = UiText(R.string.info_counting))

    private val files: Flow<List<FileEntry>?> = when (group) {
        FileGroup.Large -> report.map { it?.large }
        FileGroup.Installers -> report.map { it?.installers }
        FileGroup.Pdfs -> catalog.map { files -> files?.entries?.filter { it.isPdf } }
        else -> catalog.map { files -> files?.entries?.filter { !it.isDirectory && it.kind == group.kind } }
    }

    val state: StateFlow<FilesUiState> = combine(files, folderViews.of(key, group.view), settings.settings.map { it.showHidden }.distinctUntilChanged()) { files, view, showHidden ->
        val shown = (if (showHidden) files else files?.filterNot { it.isTuckedAway }) ?: return@combine start.copy(view = view, showHidden = showHidden)
        start.copy(
            view = view, showHidden = showHidden, content = FolderContent.Ready(shown.sortedFor(view)),
            summary = UiText(R.string.count_and_size, countOf(shown), Formatters.size(shown.sumOf { it.size })),
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), start)

    fun sortBy(sort: SortBy) = save(state.value.view.by(sort))

    fun toggleGrid() = save(state.value.view.let { it.copy(grid = !it.grid) })

    fun toggleHidden() { viewModelScope.launch { settings.setShowHidden(!state.value.showHidden) } }

    private fun save(view: FolderView) { viewModelScope.launch { folderViews.save(key, view) } }
}
