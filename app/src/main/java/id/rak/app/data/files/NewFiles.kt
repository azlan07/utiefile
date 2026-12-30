package id.rak.app.data.files

import id.rak.app.core.FileKind
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** What came to this phone last: photos, downloads, files from somebody else. */
class NewFiles(catalog: Flow<Catalog?>, scope: CoroutineScope, io: CoroutineDispatcher = Dispatchers.IO) {
    /** Null until somebody has looked. The last answer stays, so that Beranda does not start empty every time. */
    val files: StateFlow<List<FileEntry>?> = catalog.filterNotNull().map { it.entries.newest(SHOWN) }.flowOn(io).stateIn(scope, SharingStarted.WhileSubscribed(), null)

    private companion object { const val SHOWN = 4 }
}

/**
 * The [count] files that arrived last, the latest first. Files that Android found within the same ten minutes count as one
 * delivery, such as a card that was put in or a folder that was copied. Within it the date of the file itself decides.
 */
internal fun List<FileEntry>.newest(count: Int, now: Long = System.currentTimeMillis(), exists: (String) -> Boolean = { File(it).exists() }): List<FileEntry> {
    // A clock that was wrong must not keep a file on top for years.
    fun FileEntry.arrived() = (if (addedAt > 0) addedAt else modifiedAt).takeIf { it < now + DAY } ?: 0
    val order = compareByDescending<FileEntry> { it.arrived() / DELIVERY }.thenByDescending { it.modifiedAt }.thenBy { it.path }
    return asSequence().filter { it.isWorthShowing() }.sortedWith(order).filter { exists(it.path) }.take(count).toList()
}

/** Not hidden, not empty, not half downloaded, and not what an app keeps for itself. */
private fun FileEntry.isWorthShowing(): Boolean =
    !isDirectory && size > 0 && extension !in unfinished && "/." !in path && "/Android/data/" !in path && "/Android/obb/" !in path &&
        // Messengers keep pictures and documents here, but also their databases.
        (kind != FileKind.Other || "/Android/media/" !in path)

private val unfinished = setOf("crdownload", "part", "partial", "tmp", "temp", "download", "opdownload")
private const val DELIVERY = 10 * 60 * 1000L
private const val DAY = 24 * 60 * 60 * 1000L
