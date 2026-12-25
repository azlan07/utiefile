package id.rak.app.ui.files

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.R
import id.rak.app.data.cloud.NetworkState
import id.rak.app.data.cloud.drive.DRIVE_ROOT
import id.rak.app.data.cloud.drive.DriveRepository
import id.rak.app.data.cloud.drive.drivePath
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.FolderView
import id.rak.app.data.files.FolderViews
import id.rak.app.data.files.SortBy
import id.rak.app.data.files.sortedFor
import id.rak.app.ui.components.UiText
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A folder of Google Drive in the clothes of a folder on the phone. [folder] is its id. */
class DriveViewModel(
    val folder: String, private val drive: DriveRepository, private val folderViews: FolderViews, private val needsSignIn: StateFlow<Boolean>, networks: StateFlow<NetworkState>,
) : ViewModel() {
    private enum class Look { Going, Done, Failed }

    private class Known(val entries: List<FileEntry>, val seenAt: Long?)

    private val path = drivePath(folder)
    private val top = Crumb(drivePath(DRIVE_ROOT), "", UiText(R.string.drive))
    private val start = FilesUiState(listOf(top), emptyList(), showHidden = true, drive = DriveNote(refreshing = true))
    private val look = MutableStateFlow(Look.Going)
    private val crumbs = MutableStateFlow(start.crumbs)
    private var looking: Job? = null

    private val known: Flow<Known> = combine(drive.entries(folder), drive.fetchedAt(folder), ::Known)

    val state: StateFlow<FilesUiState> = combine(known, folderViews.of(path), look, needsSignIn, crumbs) { known, view, look, asks, crumbs ->
        val content = when {
            known.seenAt != null || look != Look.Failed && known.entries.isNotEmpty() -> FolderContent.Ready(known.entries.sortedFor(view))
            look == Look.Failed -> FolderContent.OutOfReach
            else -> FolderContent.Loading
        }
        start.copy(
            crumbs = crumbs, view = view, content = content,
            drive = DriveNote(refreshing = look == Look.Going && content is FolderContent.Ready, needsSignIn = asks, seenAt = known.seenAt.takeIf { look == Look.Failed }),
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), start)

    init {
        viewModelScope.launch { crumbs.value = listOf(top) + drive.trail(folder).map { (id, name) -> Crumb(drivePath(id), name) } }
        refresh()
        // By itself when the way is free again.
        viewModelScope.launch { networks.drop(1).filter { it.online && look.value == Look.Failed }.collect { refresh() } }
        viewModelScope.launch { needsSignIn.drop(1).distinctUntilChanged().filter { !it }.collect { refresh() } }
    }

    fun refresh() {
        looking?.cancel()
        looking = viewModelScope.launch {
            look.value = Look.Going
            look.value = try { drive.refresh(folder); Look.Done } catch (_: IOException) { Look.Failed }
        }
    }

    fun sortBy(sort: SortBy) = change { it.by(sort) }

    fun toggleGrid() = change { it.copy(grid = !it.grid) }

    private fun change(update: (FolderView) -> FolderView) {
        viewModelScope.launch { folderViews.save(path, update(state.value.view)) }
    }
}
