package id.rak.app.ui.files

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.R
import id.rak.app.data.cloud.CloudFiles
import id.rak.app.data.cloud.drive.driveId
import id.rak.app.data.cloud.drive.isInDrive
import id.rak.app.data.cloud.immich.isForImmich
import id.rak.app.data.files.Conflict
import id.rak.app.data.files.ConflictChoice
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.FileOperator
import id.rak.app.data.files.NameError
import id.rak.app.data.files.NameOutcome
import id.rak.app.data.files.Operation
import id.rak.app.data.files.OperationKind
import id.rak.app.data.files.OperationManager
import id.rak.app.data.files.OperationSpec
import id.rak.app.data.files.Phase
import id.rak.app.data.files.TransferError
import id.rak.app.data.files.TransferRequest
import id.rak.app.data.files.TrashRepository
import id.rak.app.data.files.ZipTool
import id.rak.app.data.files.checkName
import id.rak.app.data.files.foremost
import id.rak.app.ui.components.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Picked with "Salin" or "Pindah", waiting for a destination. */
@Immutable
data class Clipboard(val entries: List<FileEntry>, val move: Boolean) {
    val isInDrive get() = entries.any { it.isInDrive }
}

/** Where the files that are picked next will go. Asked for in Drive or Immich, picked among the files of the phone. */
sealed interface Destination {
    data class Drive(val folder: String, val name: String) : Destination
    data object Immich : Destination
}

sealed interface FileSheet {
    /** [name] is what [dir] is called. */
    data class Create(val dir: String, val name: String = "") : FileSheet
    data class NewFolder(val dir: String) : FileSheet
    data class NewTextFile(val dir: String) : FileSheet
    data class Rename(val entry: FileEntry) : FileSheet
    /** [elsewhere] is true when the list is not the folder these files lie in. */
    data class More(val entries: List<FileEntry>, val elsewhere: Boolean = false) : FileSheet
    data class NewZip(val entries: List<FileEntry>, val start: String) : FileSheet
    /** Only while the Trash is switched off. */
    data class DeleteForever(val entries: List<FileEntry>) : FileSheet
    data class Info(val entries: List<FileEntry>) : FileSheet
}

/** A short message above the dock. [undo] holds what "Urungkan" brings back from the Trash. */
data class Notice(val id: Long, val text: UiText, val undo: List<String> = emptyList())

@Immutable
data class FileActionsState(
    val selection: Map<String, FileEntry> = emptyMap(),
    val clipboard: Clipboard? = null,
    val destination: Destination? = null,
    val sheet: FileSheet? = null,
    val nameError: NameError? = null,
    val notice: Notice? = null,
    /** The one to show: the running one, or one that ended with something to say. */
    val operation: Operation? = null,
    val operationHidden: Boolean = false,
) {
    /** Files wait for a folder to land in. */
    val picking get() = clipboard != null || destination != null
}

/** What can be done to files, shared by every folder on the back stack and by the dock. */
class FileActionsViewModel(
    private val operator: FileOperator,
    private val trash: TrashRepository,
    private val operations: OperationManager,
    private val zips: ZipTool,
    /** "Memori internal" for a storage root, otherwise the name of the folder. */
    private val shownName: (dir: String) -> String = { it.substringAfterLast('/') },
    private val usesTrash: suspend () -> Boolean = { true },
    private val cloud: () -> CloudFiles = { error("No cloud") },
) : ViewModel() {
    private val _state = MutableStateFlow(FileActionsState())
    val state: StateFlow<FileActionsState> = _state.asStateFlow()

    private var noticeId = 0L
    private var hidden: Pair<Long, Conflict?>? = null

    init {
        viewModelScope.launch { operations.operations.collect(::showOperations) }
    }

    fun toggle(entry: FileEntry) = _state.update {
        it.copy(selection = if (entry.path in it.selection) it.selection - entry.path else it.selection + (entry.path to entry))
    }

    fun select(entries: Collection<FileEntry>) = _state.update { it.copy(selection = entries.associateBy { entry -> entry.path }) }

    fun clearSelection() = _state.update { it.copy(selection = emptyMap()) }

    /** Files that vanished while selected must not come along. */
    fun keepOnly(entries: List<FileEntry>) = _state.update { state ->
        if (state.selection.isEmpty()) return@update state
        val present = entries.associateBy { it.path }
        state.copy(selection = state.selection.mapNotNull { (path, _) -> present[path]?.let { path to it } }.toMap())
    }

    fun pick(move: Boolean) = _state.update {
        it.copy(clipboard = Clipboard(it.selection.values.toList(), move), selection = emptyMap(), sheet = null)
    }

    fun dropClipboard() = _state.update { it.copy(clipboard = null) }

    /** From phone to Drive this is an upload, from Drive to phone a download. */
    fun pasteInto(dir: String, dirName: String) {
        val clipboard = _state.value.clipboard ?: return
        dropClipboard()
        val drive = dir.driveId
        if (clipboard.isInDrive || drive != null) {
            viewModelScope.launch { cloud().run { if (drive == null) download(clipboard.entries, dir, dirName) else upload(clipboard.entries, drive, nameOf(drive)) } }
            return
        }
        val spec = OperationSpec(if (clipboard.move) OperationKind.Move else OperationKind.Copy, clipboard.entries.size, dir, dirName)
        operations.submit(spec) { ask, onProgress, onChange ->
            operator.transfer(TransferRequest(clipboard.entries.map { it.path }, dir, clipboard.move), ask, onProgress, onChange)
        }
    }

    fun pickFor(destination: Destination) = _state.update { it.copy(destination = destination, clipboard = null, selection = emptyMap(), sheet = null) }

    fun dropDestination() = _state.update { it.copy(destination = null, selection = emptyMap()) }

    /** Sends the selection to where it was picked for. */
    fun sendToDestination() {
        val entries = _state.value.selection.values.toList()
        when (val to = _state.value.destination) {
            is Destination.Drive -> viewModelScope.launch { cloud().upload(entries, to.folder, to.name) }
            Destination.Immich -> uploadToImmich(entries)
            null -> return
        }
        dropDestination()
    }

    fun uploadToImmich(entries: List<FileEntry>) {
        val shots = entries.filter { it.isForImmich }
        if (shots.isEmpty()) return notify(UiText(R.string.immich_only_pictures))
        _state.update { it.copy(sheet = null, selection = emptyMap()) }
        viewModelScope.launch { cloud().uploadToImmich(shots) }
    }

    fun download(entries: List<FileEntry>) {
        _state.update { it.copy(sheet = null, selection = emptyMap()) }
        viewModelScope.launch { cloud().download(entries) }
    }

    fun show(sheet: FileSheet) = _state.update { it.copy(sheet = sheet, nameError = null) }

    fun hideSheet() = _state.update { it.copy(sheet = null, nameError = null) }

    /** While typing: only what is wrong with the name itself, except that an empty field is not yet a mistake. */
    fun nameChanged(name: String) = _state.update { state -> state.copy(nameError = checkName(name)?.takeUnless { it == NameError.Empty }) }

    fun submitName(name: String) {
        val sheet = _state.value.sheet ?: return
        if (sheet is FileSheet.NewZip) {
            val error = checkName(name)
            if (error != null) _state.update { it.copy(nameError = error) } else compress(sheet.entries, name.trim())
            return
        }
        viewModelScope.launch {
            val outcome = when (sheet) {
                is FileSheet.NewFolder -> sheet.dir.driveId?.let { cloud().createFolder(it, name) } ?: operator.createFolder(sheet.dir, name)
                is FileSheet.NewTextFile -> operator.createTextFile(sheet.dir, withTextSuffix(name))
                is FileSheet.Rename -> if (name.trim() == sheet.entry.name) NameOutcome.Done(sheet.entry.path) else sheet.entry.path.driveId?.let { cloud().rename(it, name) } ?: operator.rename(sheet.entry.path, name)
                else -> return@launch
            }
            val error = outcome.errorOrNull()
            if (error != null) _state.update { it.copy(nameError = error) } else _state.update { it.copy(sheet = null, nameError = null, selection = emptyMap()) }
        }
    }

    fun delete() {
        val entries = _state.value.selection.values.toList()
        delete(entries)
    }

    fun delete(entries: List<FileEntry>) {
        if (entries.isEmpty()) return
        if (entries.first().isInDrive) return deleteInDrive(entries)
        viewModelScope.launch {
            if (!usesTrash()) return@launch show(FileSheet.DeleteForever(entries))
            clearSelection()
            val outcome = trash.moveToTrash(entries.map { it.path })
            if (outcome.failed.isEmpty()) {
                notify(UiText(R.string.trash_moved, countOf(entries)), outcome.ids)
            } else {
                notify(UiText(R.string.trash_failed, outcome.failed.first(), outcome.failed.size), outcome.ids)
            }
        }
    }

    private fun deleteInDrive(entries: List<FileEntry>) {
        clearSelection()
        viewModelScope.launch {
            val outcome = cloud().trash(entries)
            notify(if (outcome.failed.isEmpty()) UiText(R.string.drive_trashed, countOf(entries)) else UiText(R.string.trash_failed, outcome.failed.first(), outcome.failed.size), outcome.ids)
        }
    }

    /** The owner has just said yes. By way of the Trash, so that the same rules protect system folders and a half-done delete stays recoverable. */
    fun deleteForever(sheet: FileSheet.DeleteForever) {
        hideSheet()
        clearSelection()
        viewModelScope.launch {
            val moved = trash.moveToTrash(sheet.entries.map { it.path })
            val failed = moved.failed + trash.deleteForever(moved.ids)
            notify(if (failed.isEmpty()) UiText(R.string.trash_deleted, moved.ids.size) else UiText(R.string.trash_failed, failed.first(), failed.size))
        }
    }

    /** Next to the first of [entries]. Their own folder is where people look for it. */
    private fun compress(entries: List<FileEntry>, name: String) {
        _state.update { it.copy(sheet = null, nameError = null, selection = emptyMap()) }
        val dir = entries.first().path.substringBeforeLast('/')
        operations.submit(OperationSpec(OperationKind.Compress, entries.size, dir, shownName(dir))) { _, onProgress, onChange ->
            zips.create(entries.map { it.path }, dir, if (name.endsWith(".zip", ignoreCase = true)) name else "$name.zip", onProgress, onChange)
        }
    }

    /** Into a new folder next to the ZIP. */
    fun extract(path: String) {
        _state.update { it.copy(sheet = null, selection = emptyMap()) }
        val dir = path.substringBeforeLast('/')
        operations.submit(OperationSpec(OperationKind.Extract, 1, dir, shownName(dir))) { _, onProgress, onChange -> zips.extract(path, dir, onProgress, onChange) }
    }

    fun undo(notice: Notice) {
        dismissNotice(notice)
        viewModelScope.launch {
            val outcome = if (notice.undo.first().driveId != null) cloud().restore(notice.undo) else trash.restore(notice.undo)
            if (outcome.failed.isNotEmpty()) notify(UiText(R.string.trash_restore_failed, outcome.failed.first()))
        }
    }

    fun restore(ids: List<String>) {
        viewModelScope.launch {
            val outcome = trash.restore(ids)
            val failed = outcome.failed.firstOrNull()
            notify(if (failed != null) UiText(R.string.trash_restore_failed, failed) else UiText(R.string.trash_restored, outcome.restored.size))
        }
    }

    /** The screen has asked for confirmation by now. */
    fun deleteForever(ids: List<String>) {
        viewModelScope.launch {
            val failed = trash.deleteForever(ids).firstOrNull()
            notify(if (failed != null) UiText(R.string.trash_delete_failed, failed) else UiText(R.string.trash_deleted, ids.size))
        }
    }

    fun notify(text: UiText, undo: List<String> = emptyList()) = _state.update { it.copy(notice = Notice(++noticeId, text, undo)) }

    fun dismissNotice(notice: Notice) = _state.update { if (it.notice?.id == notice.id) it.copy(notice = null) else it }

    fun answer(choice: ConflictChoice, applyToAll: Boolean) {
        _state.value.operation?.let { operations.answer(it.id, choice, applyToAll) }
    }

    fun cancelOperation() {
        _state.value.operation?.let { operations.cancel(it.id) }
    }

    /** The work goes on; only the sheet goes away. A new question brings it back. */
    fun hideOperation() {
        val operation = _state.value.operation ?: return
        if (operation.phase.ended) {
            operations.dismiss(operation.id)
        } else {
            hidden = operation.id to operation.conflict
            _state.update { it.copy(operationHidden = true) }
        }
    }

    fun revealOperation() {
        hidden = null
        _state.update { it.copy(operationHidden = false) }
    }

    private fun showOperations(all: List<Operation>) {
        for (operation in all) resultOf(operation)?.let { text ->
            if (operation.spec.kind != OperationKind.Open || operation.phase !is Phase.Done) notify(text) // the file itself is the result
            operations.dismiss(operation.id)
        }
        val shown = all.filter { resultOf(it) == null }.foremost()
        _state.update { it.copy(operation = shown, operationHidden = shown != null && hidden == shown.id to shown.conflict) }
    }

    /** A result that fits in one line. Null while running, and for everything that needs the sheet. */
    private fun resultOf(operation: Operation): UiText? = when (val phase = operation.phase) {
        is Phase.Done -> when {
            phase.summary.failed.isNotEmpty() -> null
            phase.summary.already > 0 -> if (phase.summary.done == 0) UiText(R.string.immich_already, phase.summary.already) else UiText(R.string.immich_some_already, phase.summary.done, phase.summary.already)
            phase.summary.done == 0 -> UiText(R.string.operation_all_skipped)
            else -> operation.spec.doneText(phase.summary.done)
        }
        is Phase.Failed -> if (phase.error == TransferError.AlreadyThere) phase.error.message() else null
        Phase.Cancelled -> UiText(R.string.operation_cancelled)
        else -> null
    }

    private val Operation.conflict get() = (phase as? Phase.NeedsAnswer)?.conflict

    private fun withTextSuffix(name: String) = name.trim().let { if (it.isEmpty() || '.' in it) it else "$it.txt" }
}
