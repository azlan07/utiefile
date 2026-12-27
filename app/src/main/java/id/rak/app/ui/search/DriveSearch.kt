package id.rak.app.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.R
import id.rak.app.data.cloud.drive.DriveRepository
import id.rak.app.data.files.FileEntry
import id.rak.app.ui.components.EmptyState
import id.rak.app.ui.components.FileRow
import id.rak.app.ui.components.Place
import id.rak.app.ui.components.latest
import id.rak.app.ui.files.LoadingRows
import id.rak.app.ui.files.SelectionHeader
import id.rak.app.ui.files.driveMetaOf
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

@Immutable
sealed interface DriveFinds {
    data object Nothing : DriveFinds
    data object Searching : DriveFinds
    data object OutOfReach : DriveFinds
    data class Found(val files: List<FileEntry>) : DriveFinds
}

/** Google does the searching, so there is a short wait for the end of a word before it is asked. */
@OptIn(ExperimentalCoroutinesApi::class)
class DriveSearchViewModel(private val drive: DriveRepository) : ViewModel() {
    private val _text = MutableStateFlow("")
    val text: StateFlow<String> = _text
    private val attempt = MutableStateFlow(0)

    val state: StateFlow<DriveFinds> = combine(_text, attempt) { text, _ -> text.trim() }.transformLatest { text ->
        if (text.isEmpty()) return@transformLatest emit(DriveFinds.Nothing)
        emit(DriveFinds.Searching)
        delay(TYPING_MILLIS)
        val found = try { drive.search(text) } catch (_: IOException) { return@transformLatest emit(DriveFinds.OutOfReach) }
        emitAll(drive.these(found).map { DriveFinds.Found(it) })
    }.stateIn(viewModelScope, SharingStarted.Lazily, DriveFinds.Nothing) // coming back from a folder must not ask again

    fun type(text: String) { _text.value = text }

    fun again() { attempt.value++ }

    private companion object {
        const val TYPING_MILLIS = 400L
    }
}

@Composable
fun DriveSearchScreen(text: String, state: DriveFinds, selection: Map<String, FileEntry>, actions: SearchActions, onAgain: () -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val files = (state as? DriveFinds.Found)?.files.orEmpty()
    BackHandler(selection.isNotEmpty(), actions.clearSelection)
    Column(Modifier.fillMaxSize().imePadding()) {
        if (selection.isNotEmpty()) SelectionHeader(selection.values, onClear = actions.clearSelection, onAll = { actions.select(files) }) else SearchField(text, stringResource(R.string.drive_search), actions)
        when (state) {
            DriveFinds.Nothing -> EmptyState(stringResource(R.string.drive_search_title), stringResource(R.string.drive_search_body))
            DriveFinds.Searching -> LoadingRows()
            DriveFinds.OutOfReach -> EmptyState(stringResource(R.string.drive_unreachable_title), stringResource(R.string.drive_offline), action = stringResource(R.string.action_try_again), onAction = onAgain)
            is DriveFinds.Found -> if (files.isEmpty()) EmptyState(stringResource(R.string.search_none_title), stringResource(R.string.drive_search_none)) else {
                val open = latest<FileEntry> { keyboard?.hide(); actions.open(it) }
                val toggle = latest<FileEntry> { keyboard?.hide(); actions.toggle(it) }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp)) {
                    itemsIndexed(files, key = { _, entry -> entry.path }) { index, entry ->
                        FileRow(
                            entry, driveMetaOf(entry), entry.path in selection, selection.isNotEmpty(), onOpen = { open(entry) }, onSelect = { toggle(entry) },
                            stringResource(R.string.action_select), Modifier.animateItem(), longPress = true, place = Place.of(index, files.size),
                        )
                    }
                }
            }
        }
    }
}
