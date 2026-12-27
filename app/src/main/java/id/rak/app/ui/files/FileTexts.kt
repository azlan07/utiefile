package id.rak.app.ui.files

import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.NameError
import id.rak.app.data.files.OperationKind
import id.rak.app.data.files.OperationSpec
import id.rak.app.data.files.Summary
import id.rak.app.data.files.TransferError
import id.rak.app.data.files.titleId
import id.rak.app.data.storage.Volume
import id.rak.app.ui.components.UiText

/** "3 file", "2 folder", or "5 item" when both are in it. */
fun countOf(entries: Collection<FileEntry>): UiText {
    val folders = entries.count { it.isDirectory }
    return when (folders) {
        0 -> UiText(R.string.count_files, entries.size)
        entries.size -> UiText(R.string.count_folders, entries.size)
        else -> UiText(R.string.count_items, entries.size)
    }
}

fun OperationSpec.title() = UiText(titleId, count, targetName)

fun OperationSpec.doneText(summary: Summary): UiText { val done = summary.done; return when (kind) {
    OperationKind.Copy -> UiText(R.string.operation_copied, done, targetName)
    OperationKind.Move -> UiText(R.string.operation_moved, done, targetName)
    OperationKind.Upload -> UiText(R.string.operation_uploaded, done, targetName)
    OperationKind.Download, OperationKind.Open -> UiText(R.string.operation_downloaded, done, targetName)
    OperationKind.Lock -> UiText(R.string.operation_locked, done)
    OperationKind.Unlock -> UiText(R.string.operation_unlocked, done)
    OperationKind.Backup -> UiText(R.string.operation_backed_up, targetName)
    OperationKind.Restore -> UiText(R.string.operation_restored, done)
    OperationKind.Shrink -> when {
        done == 0 -> UiText(R.string.operation_small_already)
        summary.already > 0 -> UiText(R.string.operation_shrunk_some, Formatters.size(summary.saved), summary.already)
        else -> UiText(R.string.operation_shrunk, Formatters.size(summary.saved))
    }
} }

fun TransferError?.message(): UiText = when (this) {
    is TransferError.NoSpace -> UiText(R.string.error_no_space, Formatters.size(missing))
    TransferError.IntoItself -> UiText(R.string.error_into_itself)
    TransferError.AlreadyThere -> UiText(R.string.error_already_there)
    is TransferError.Protected -> UiText(R.string.error_protected, name)
    TransferError.ReadOnly -> UiText(R.string.error_read_only)
    TransferError.TargetGone -> UiText(R.string.error_target_gone)
    TransferError.BrokenArchive -> UiText(R.string.error_broken_archive)
    TransferError.WriteFailed -> UiText(R.string.error_write_failed)
    TransferError.CloudFull -> UiText(R.string.error_cloud_full)
    TransferError.KeyRefused -> UiText(R.string.immich_key_refused)
    TransferError.LockedDocument -> UiText(R.string.error_locked_document)
    TransferError.BrokenDocument -> UiText(R.string.error_broken_document)
    TransferError.SignedDocument -> UiText(R.string.error_signed_document)
    TransferError.TooLarge -> UiText(R.string.error_too_large)
    TransferError.Animated -> UiText(R.string.error_animated)
    is TransferError.MissingPermission -> UiText(R.string.immich_missing_permission, name)
    null -> UiText(R.string.error_unknown)
}

fun NameError.message(): UiText = when (this) {
    NameError.Empty -> UiText(R.string.name_empty)
    is NameError.Forbidden -> UiText(R.string.name_forbidden, char.toString())
    NameError.TooLong -> UiText(R.string.name_too_long)
    NameError.Taken -> UiText(R.string.name_taken)
    NameError.Protected -> UiText(R.string.name_protected)
    NameError.Failed -> UiText(R.string.name_failed)
}

/** Several cards need the system's names to tell them apart. */
fun Volume.label(all: List<Volume>): UiText = when {
    !removable -> UiText(R.string.volume_internal)
    all.count { it.removable } > 1 && systemName.isNotBlank() -> UiText(R.string.volume_named, systemName)
    else -> UiText(R.string.volume_card)
}
