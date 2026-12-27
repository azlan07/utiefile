package id.rak.app.ui.files

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.core.FileKind
import id.rak.app.core.Formatters
import id.rak.app.data.cloud.drive.driveId
import id.rak.app.data.cloud.drive.isInDrive
import id.rak.app.data.cloud.immich.isForImmich
import id.rak.app.data.shrink.ShrinkLevel
import id.rak.app.data.shrink.canShrink
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.FolderView
import id.rak.app.data.files.Measure
import id.rak.app.data.files.SortBy
import id.rak.app.data.files.suffixOf
import id.rak.app.ui.components.FadingText
import id.rak.app.ui.components.RakButton
import id.rak.app.ui.components.RakSheet
import id.rak.app.ui.components.RakTextButton
import id.rak.app.ui.components.SegmentRow
import id.rak.app.ui.components.UiText
import id.rak.app.ui.components.text
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakType

/** One line of a sheet that leads somewhere. */
@Composable
fun SheetAction(label: String, @DrawableRes icon: Int, onClick: () -> Unit, enabled: Boolean = true) {
    if (!enabled) return
    Row(
        Modifier.fillMaxWidth().clip(RakShape.box).clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = LocalRakColors.current.inkMuted)
        Text(label, style = RakType.rowTitle)
    }
}

@Composable
internal fun SortSheet(view: FolderView, onSort: (SortBy) -> Unit, onDismiss: () -> Unit) {
    val colors = LocalRakColors.current
    RakSheet(stringResource(R.string.sort_title), onDismiss) {
        Column(Modifier.padding(top = 12.dp).selectableGroup()) {
            for (sort in SortBy.entries) {
                val active = sort == view.sort
                Row(
                    Modifier.fillMaxWidth().clip(RakShape.box).selectable(active, role = Role.RadioButton) { onSort(sort) }.defaultMinSize(minHeight = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(sort.label), Modifier.weight(1f), style = RakType.rowTitle, color = if (active) colors.primary else colors.ink)
                    if (active) {
                        Text(stringResource(view.directionLabel), Modifier.padding(end = 8.dp), style = RakType.rowMeta, color = colors.inkMuted)
                        Icon(painterResource(if (view.descending) R.drawable.ic_arrow_downward else R.drawable.ic_arrow_upward), contentDescription = null, tint = colors.primary)
                    }
                }
            }
        }
    }
}

/** For a new folder, a new text file and a rename. The part before the extension is ready to be typed over. */
@Composable
internal fun NameSheet(title: String, start: String, isDirectory: Boolean, confirm: String, error: UiText?, onChange: (String) -> Unit, onSubmit: (String) -> Unit, onDismiss: () -> Unit) {
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(start, TextRange(0, start.length - suffixOf(start, isDirectory).length)))
    }
    val focus = remember { FocusRequester() }
    RakSheet(title, onDismiss) {
        LaunchedEffect(Unit) { focus.requestFocus() }
        OutlinedTextField(
            value, { value = it; onChange(it.text) },
            Modifier.fillMaxWidth().padding(top = 16.dp).focusRequester(focus).testTag("name-field"),
            label = { Text(stringResource(R.string.name_label)) },
            isError = error != null,
            supportingText = error?.let { { Text(it.text()) } },
            singleLine = true, shape = RakShape.box, textStyle = RakType.body,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions { onSubmit(value.text) },
        )
        RakButton(confirm, { onSubmit(value.text) }, Modifier.fillMaxWidth().padding(top = 16.dp).imePadding())
    }
}

/** The question before anything is gone for good. */
@Composable
internal fun DeleteForeverSheet(entries: List<FileEntry>, onDelete: () -> Unit, onDismiss: () -> Unit) {
    RakSheet(stringResource(R.string.trash_confirm_title, countOf(entries).text()), onDismiss) {
        Text(stringResource(R.string.trash_confirm_body), Modifier.padding(top = 8.dp, bottom = 24.dp), style = RakType.body, color = LocalRakColors.current.inkMuted)
        RakButton(stringResource(R.string.trash_delete_forever), onDelete, Modifier.fillMaxWidth())
        RakTextButton(stringResource(R.string.action_cancel), onDismiss, Modifier.fillMaxWidth().padding(top = 4.dp))
    }
}

@Composable
internal fun InfoSheet(entries: List<FileEntry>, measure: suspend (List<FileEntry>) -> Measure, onDismiss: () -> Unit) {
    val single = entries.singleOrNull()
    val total by produceState<Measure?>(null, entries) { value = measure(entries) }
    RakSheet(single?.name ?: countOf(entries).text(), onDismiss) {
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (single != null) InfoLine(R.string.info_type, single.typeName())
            val inDrive = entries.any { it.isInDrive }
            // Drive does not say how much is in a folder, and its own documents have no size.
            if (!inDrive || entries.none { it.isDirectory || it.size == 0L }) InfoLine(R.string.info_size, total?.let { Formatters.size(it.bytes) } ?: stringResource(R.string.info_counting))
            if (!inDrive && entries.any { it.isDirectory }) {
                InfoLine(R.string.info_contents, total?.let { stringResource(R.string.count_files, Formatters.count(it.files)) } ?: stringResource(R.string.info_counting))
            }
            if (single != null) {
                InfoLine(R.string.info_modified, Formatters.dateTime(single.modifiedAt))
                InfoLine(R.string.info_location, if (inDrive) stringResource(R.string.drive) else single.path.substringBeforeLast('/'))
            }
        }
    }
}

@Composable
private fun InfoLine(label: Int, value: String) = Column(Modifier.semantics(mergeDescendants = true) { }) {
    Text(stringResource(label), style = RakType.rowMeta, color = LocalRakColors.current.inkMuted)
    Text(value, style = RakType.body)
}

@Composable
private fun FileEntry.typeName(): String {
    if (isDirectory) return stringResource(R.string.info_type_folder)
    val kindName = stringResource(kind.label)
    return if (extension.isEmpty()) kindName else UiText(R.string.info_type_file, kindName, extension.uppercase()).text()
}

internal val FileKind.label get() = when (this) {
    FileKind.Photo -> R.string.kind_photo
    FileKind.Video -> R.string.kind_video
    FileKind.App -> R.string.kind_app
    FileKind.Audio -> R.string.kind_audio
    FileKind.Other -> R.string.kind_other
    FileKind.Document -> R.string.kind_document
}

private val ShrinkLevel.label get() = when (this) { ShrinkLevel.Light -> R.string.shrink_light; ShrinkLevel.Medium -> R.string.shrink_medium; ShrinkLevel.Strong -> R.string.shrink_strong }
private val ShrinkLevel.body get() = when (this) { ShrinkLevel.Light -> R.string.shrink_light_body; ShrinkLevel.Medium -> R.string.shrink_medium_body; ShrinkLevel.Strong -> R.string.shrink_strong_body }

/** How small, and whether the original has to stay. */
@Composable
internal fun ShrinkSheet(entries: List<FileEntry>, onShrink: (ShrinkLevel, replace: Boolean) -> Unit, onDismiss: () -> Unit) {
    var level by rememberSaveable { mutableStateOf(ShrinkLevel.Medium) }
    var replace by rememberSaveable { mutableStateOf(false) }
    val colors = LocalRakColors.current
    RakSheet(stringResource(R.string.shrink_title, countOf(entries).text()), onDismiss) {
        Text(stringResource(R.string.shrink_now, Formatters.size(entries.sumOf { it.size })), Modifier.padding(top = 4.dp, bottom = 16.dp), style = RakType.rowMeta, color = colors.inkMuted)
        SegmentRow(ShrinkLevel.entries.map { stringResource(it.label) }, level.ordinal, { level = ShrinkLevel.entries[it] })
        // With large letters the words give way, never the button.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            FadingText(stringResource(level.body), RakType.body, Modifier.padding(top = 12.dp))
            if (entries.any { it.kind != FileKind.Photo }) Text(stringResource(R.string.shrink_document_note), Modifier.padding(top = 8.dp), style = RakType.rowMeta, color = colors.inkMuted)
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp).clip(RakShape.box).toggleable(replace, role = Role.Checkbox) { replace = it }.defaultMinSize(minHeight = 56.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(painterResource(if (replace) R.drawable.ic_check_box else R.drawable.ic_check_box_outline_blank), contentDescription = null, tint = if (replace) colors.primary else colors.inkMuted)
                Column {
                    Text(stringResource(R.string.shrink_replace), style = RakType.rowTitle)
                    FadingText(stringResource(if (replace) R.string.shrink_replace_on else R.string.shrink_replace_off), RakType.rowMeta, color = colors.inkMuted)
                }
            }
        }
        RakButton(stringResource(R.string.shrink_action), { onShrink(level, replace) }, Modifier.fillMaxWidth())
    }
}

/** Draws whichever sheet the actions ask for. */
@Composable
fun FileSheets(
    state: FileActionsState, actions: FileActionsViewModel, askToNotify: () -> Unit, showInFolder: (path: String) -> Unit, addToPlaylist: (List<FileEntry>) -> Unit,
    /** Opens the phone's files to choose what goes to Drive. */
    uploadTo: (Destination) -> Unit, uploadToImmich: (List<FileEntry>) -> Unit, sendOverWifi: (List<FileEntry>) -> Unit, lock: (List<FileEntry>) -> Unit, measure: suspend (List<FileEntry>) -> Measure,
) {
    val dismiss = actions::hideSheet
    @Composable
    fun NameOf(title: Int, start: String, confirm: Int, isDirectory: Boolean) =
        NameSheet(stringResource(title), start, isDirectory, stringResource(confirm), state.nameError?.message(), actions::nameChanged, actions::submitName, dismiss)
    when (val sheet = state.sheet) {
        is FileSheet.Create -> RakSheet(stringResource(R.string.action_make), dismiss) {
            Column(Modifier.padding(top = 8.dp)) {
                SheetAction(stringResource(R.string.create_folder), R.drawable.ic_create_new_folder, { actions.show(FileSheet.NewFolder(sheet.dir)) })
                val drive = sheet.dir.driveId
                if (drive == null) SheetAction(stringResource(R.string.create_text), R.drawable.ic_note_add, { actions.show(FileSheet.NewTextFile(sheet.dir)) })
                else SheetAction(stringResource(R.string.create_upload), R.drawable.ic_upload, { uploadTo(Destination.Drive(drive, sheet.name)) })
            }
        }
        is FileSheet.NewFolder -> NameOf(R.string.create_folder, "", R.string.action_make, isDirectory = true)
        is FileSheet.NewTextFile -> NameOf(R.string.create_text, "", R.string.action_make, isDirectory = false)
        is FileSheet.Rename -> NameOf(R.string.action_rename, sheet.entry.name, R.string.action_save, sheet.entry.isDirectory)
        is FileSheet.More -> RakSheet(countOf(sheet.entries).text(), dismiss) {
            Column(Modifier.padding(top = 8.dp)) {
                val single = sheet.entries.singleOrNull()
                val onPhone = sheet.entries.none { it.isInDrive }
                if (sheet.elsewhere && single != null) {
                    SheetAction(stringResource(R.string.action_show_in_folder), R.drawable.ic_folder_open, { dismiss(); actions.clearSelection(); showInFolder(single.path) })
                }
                if (onPhone && sheet.entries.any { it.isSong || it.isDirectory }) {
                    SheetAction(stringResource(R.string.playlist_add), R.drawable.ic_playlist_add, { dismiss(); actions.clearSelection(); addToPlaylist(sheet.entries) })
                }
                if (onPhone) SheetAction(stringResource(R.string.share_title), R.drawable.ic_wifi, { dismiss(); actions.clearSelection(); sendOverWifi(sheet.entries) })
                if (onPhone && sheet.entries.any { it.isForImmich }) SheetAction(stringResource(R.string.immich_upload), R.drawable.ic_upload, { uploadToImmich(sheet.entries) })
                SheetAction(stringResource(R.string.action_rename), R.drawable.ic_edit, { single?.let { actions.show(FileSheet.Rename(it)) } }, enabled = single != null)
                val large = sheet.entries.filter { it.canShrink }
                if (onPhone && large.isNotEmpty()) SheetAction(stringResource(R.string.shrink_action), R.drawable.ic_compress, { actions.show(FileSheet.Shrink(large)) })
                if (onPhone) SheetAction(stringResource(R.string.vault_lock), R.drawable.ic_lock, { dismiss(); actions.clearSelection(); lock(sheet.entries) })
                SheetAction(stringResource(R.string.action_info), R.drawable.ic_info, { actions.show(FileSheet.Info(sheet.entries)) })
            }
        }
        is FileSheet.DeleteForever -> DeleteForeverSheet(sheet.entries, onDelete = { actions.deleteForever(sheet) }, dismiss)
        is FileSheet.Shrink -> ShrinkSheet(sheet.entries, onShrink = { level, replace -> askToNotify(); actions.shrink(sheet.entries, level, replace) }, dismiss)
        is FileSheet.Info -> InfoSheet(sheet.entries, measure, dismiss)
        null -> {}
    }
}

