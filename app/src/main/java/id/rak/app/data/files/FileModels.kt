package id.rak.app.data.files

import id.rak.app.core.FileKind
import id.rak.app.core.NaturalOrder
import id.rak.app.core.foldForSearch

data class FileEntry(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val modifiedAt: Long,
    /** Only for files that are not on the phone. */
    val mimeType: String? = null,
    /** When it came to this phone, which the date of a copy does not tell. 0 where nobody asked. */
    val addedAt: Long = 0,
) {
    val isHidden get() = name.startsWith('.')
    val extension: String get() = if (isDirectory) "" else googleTypes[mimeType] ?: extensionOf(name)
    val kind: FileKind by lazy(LazyThreadSafetyMode.PUBLICATION) { googleTypes[mimeType]?.let { FileKind.Document } ?: FileKind.of(name) }
    val sortKey: String by lazy(LazyThreadSafetyMode.PUBLICATION) { foldForSearch(name) }
}

/** Google's documents have no ending. These say what they are most like. */
private val googleTypes = mapOf(
    "application/vnd.google-apps.document" to "doc", "application/vnd.google-apps.spreadsheet" to "xls", "application/vnd.google-apps.presentation" to "ppt",
)

/** Lower case, without the dot. Empty for "README" and ".nomedia". */
fun extensionOf(name: String): String = name.lastIndexOf('.').let { if (it <= 0) "" else name.substring(it + 1).lowercase() }

enum class SortBy { Name, Date, Size, Type }

data class FolderView(val sort: SortBy = SortBy.Name, val descending: Boolean = false, val grid: Boolean = false) {
    /** Choosing the current order turns it around. New dates and sizes start with the most interesting end. */
    fun by(target: SortBy) = if (sort == target) copy(descending = !descending) else copy(sort = target, descending = target == SortBy.Date || target == SortBy.Size)
}

/** Folders always come first. Equal dates, sizes and types fall back to the name. */
fun List<FileEntry>.sortedFor(view: FolderView): List<FileEntry> {
    val byName = compareBy(NaturalOrder, FileEntry::sortKey).thenBy(FileEntry::name)
    val order: Comparator<FileEntry> = when (view.sort) {
        SortBy.Name -> byName
        SortBy.Date -> compareBy(FileEntry::modifiedAt)
        SortBy.Size -> compareBy(FileEntry::size)
        SortBy.Type -> compareBy(FileEntry::extension)
    }
    return sortedWith(
        compareByDescending(FileEntry::isDirectory).then(if (view.descending) order.reversed() else order).then(byName),
    )
}

sealed interface Listing {
    data class Ready(val entries: List<FileEntry>) : Listing
    /** Deleted, moved, or on a card that was pulled out. */
    data object Missing : Listing
    /** It exists, but Android or the file system refuses. */
    data object Unreadable : Listing
}

enum class ConflictChoice { KeepBoth, Replace, Skip }

data class Conflict(val incoming: FileEntry, val existing: FileEntry)

data class TransferRequest(val sources: List<String>, val targetDir: String, val move: Boolean)

/** Why work is standing still although nothing is wrong with it. */
enum class Hold { Offline, NoWifi, Unreachable, SignIn }

data class Progress(val bytes: Long, val totalBytes: Long, val files: Int, val totalFiles: Int, val current: String, val hold: Hold? = null) {
    /** By size, or by count when nothing has to be written. */
    val fraction: Float get() = when {
        totalBytes > 0 -> bytes.toFloat() / totalBytes
        totalFiles > 0 -> files.toFloat() / totalFiles
        else -> 0f
    }
    val percent: Int get() = (fraction * 100).toInt()
}

/** Where something went. [from] is null for a new file, [to] is null for one that was deleted. Covers everything below a folder. */
data class PathChange(val from: String?, val to: String?)

/** [already] counts what the other side had before. */
data class Summary(
    val done: Int = 0, val skipped: Int = 0, val failed: List<String> = emptyList(), val already: Int = 0,
    /** Why, by the names in [failed]. */
    val reasons: Map<String, TransferError> = emptyMap(),
    /** New files that are worth a look. */
    val made: List<String> = emptyList(),
    /** Bytes that are not needed any more. */
    val saved: Long = 0,
)

sealed interface TransferError {
    data class NoSpace(val missing: Long) : TransferError
    data object IntoItself : TransferError
    data object AlreadyThere : TransferError
    data class Protected(val name: String) : TransferError
    data object TargetGone : TransferError
    data object ReadOnly : TransferError
    data object BrokenArchive : TransferError
    data object WriteFailed : TransferError
    /** The account has no room left. */
    data object CloudFull : TransferError
    data object KeyRefused : TransferError
    data class MissingPermission(val name: String) : TransferError
    data object LockedDocument : TransferError
    data object BrokenDocument : TransferError
    data object SignedDocument : TransferError
    data object TooLarge : TransferError
    data object Animated : TransferError
}

sealed interface TransferOutcome {
    data class Finished(val summary: Summary) : TransferOutcome
    /** Refused before anything was touched. */
    data class Rejected(val error: TransferError) : TransferOutcome
}

sealed interface NameError {
    data object Empty : NameError
    data class Forbidden(val char: Char) : NameError
    data object TooLong : NameError
    data object Taken : NameError
    data object Protected : NameError
    data object Failed : NameError
}

sealed interface NameOutcome {
    data class Done(val path: String) : NameOutcome
    data class Failed(val error: NameError) : NameOutcome

    fun errorOrNull(): NameError? = (this as? Failed)?.error
}

data class DeleteOutcome(val ids: List<String> = emptyList(), val failed: List<String> = emptyList())

data class RestoreOutcome(val restored: List<String> = emptyList(), val failed: List<String> = emptyList())
