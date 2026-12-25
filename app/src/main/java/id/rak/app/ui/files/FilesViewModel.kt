package id.rak.app.ui.files

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.FileRepository
import id.rak.app.data.files.FolderView
import id.rak.app.data.files.FolderViews
import id.rak.app.data.files.Listing
import id.rak.app.data.files.SortBy
import id.rak.app.data.files.sortedFor
import id.rak.app.data.prefs.SettingsRepository
import id.rak.app.data.storage.Volume
import id.rak.app.data.storage.Volumes
import id.rak.app.ui.components.UiText
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface FolderContent {
    data object Loading : FolderContent
    data object Missing : FolderContent
    data object Unreadable : FolderContent
    /** Android 11 and later keep Android/data and Android/obb to themselves, whatever the user allows. */
    data object KeptByAndroid : FolderContent
    /** A folder in Drive that was never seen, and cannot be reached now. */
    data object OutOfReach : FolderContent
    @Immutable data class Ready(val entries: List<FileEntry>) : FolderContent
}

/** One step of the path. [label] is set for a volume, folders show their own name. */
@Immutable
data class Crumb(val path: String, val name: String, val label: UiText? = null)

/** How a folder in Drive stands. [seenAt] is set when what is shown may be old. */
@Immutable
data class DriveNote(val refreshing: Boolean = false, val needsSignIn: Boolean = false, val seenAt: Long? = null)

@Immutable
data class FilesUiState(
    val crumbs: List<Crumb>,
    val volumes: List<Volume>,
    val view: FolderView = FolderView(),
    val showHidden: Boolean = false,
    val content: FolderContent = FolderContent.Loading,
    /** Path to milliseconds, for the songs the library knows. */
    val durations: Map<String, Long> = emptyMap(),
    /** Stands in place of the path when this is not a folder but a list from the whole phone. */
    val summary: UiText? = null,
    /** Null on the phone. */
    val drive: DriveNote? = null,
) {
    val here get() = crumbs.last()
}

class FilesViewModel(
    val path: String,
    private val files: FileRepository,
    private val folderViews: FolderViews,
    private val settings: SettingsRepository,
    volumes: Volumes,
    durations: Flow<Map<String, Long>> = flowOf(emptyMap()),
) : ViewModel() {
    private val mounted = volumes.all()
    private val start = FilesUiState(crumbsOf(path, mounted), mounted)
    private val counts = ConcurrentHashMap<String, Pair<Long, Int?>>()

    val state: StateFlow<FilesUiState> = combine(
        files.watch(path),
        folderViews.of(path),
        settings.settings.map { it.showHidden }.distinctUntilChanged(),
        durations,
    ) { listing, view, showHidden, lengths ->
        start.copy(view = view, showHidden = showHidden, content = contentOf(listing, view, showHidden), durations = lengths)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), start)

    fun sortBy(sort: SortBy) = change { it.by(sort) }

    fun toggleGrid() = change { it.copy(grid = !it.grid) }

    fun toggleHidden() {
        viewModelScope.launch { settings.setShowHidden(!state.value.showHidden) }
    }

    suspend fun childCount(folder: FileEntry): Int? {
        val hidden = state.value.showHidden
        val key = "$hidden${folder.path}"
        counts[key]?.let { (modifiedAt, count) -> if (modifiedAt == folder.modifiedAt) return count }
        return files.childCount(folder.path, hidden).also { counts[key] = folder.modifiedAt to it }
    }

    private fun change(update: (FolderView) -> FolderView) {
        viewModelScope.launch { folderViews.save(path, update(state.value.view)) }
    }

    private fun contentOf(listing: Listing, view: FolderView, showHidden: Boolean): FolderContent = when (listing) {
        is Listing.Ready -> FolderContent.Ready((if (showHidden) listing.entries else listing.entries.filterNot { it.isHidden }).sortedFor(view))
        Listing.Missing -> FolderContent.Missing
        Listing.Unreadable -> if (isKeptByAndroid(path)) FolderContent.KeptByAndroid else FolderContent.Unreadable
    }
}

private val keptByAndroid = Regex(".*/Android/(data|obb)(/.*)?", RegexOption.IGNORE_CASE)

internal fun isKeptByAndroid(path: String) = keptByAndroid.matches(path)

internal fun crumbsOf(path: String, volumes: List<Volume>): List<Crumb> {
    val volume = volumes.filter { path == it.path || path.startsWith("${it.path}/") }.maxByOrNull { it.path.length }
        ?: return listOf(Crumb(path, path.substringAfterLast('/')))
    val crumbs = mutableListOf(Crumb(volume.path, "", volume.label(volumes)))
    for (name in path.removePrefix(volume.path).split('/').filter { it.isNotEmpty() }) crumbs += Crumb("${crumbs.last().path}/$name", name)
    return crumbs
}
