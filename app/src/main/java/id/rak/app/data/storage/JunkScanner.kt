package id.rak.app.data.storage

import id.rak.app.core.FileKind
import id.rak.app.data.files.FileEntry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** What could go. [duplicates] is null until the slow comparison is through. */
data class JunkReport(val large: List<FileEntry> = emptyList(), val installers: List<FileEntry> = emptyList(), val duplicates: List<List<FileEntry>>? = null) {
    /** Every file counts once, and one of each duplicate stays. */
    val freeable: Long get() = (large + installers + duplicates.orEmpty().flatMap { it.drop(1) }).distinctBy { it.path }.sumOf { it.size }
}

/** Looks for files that are worth a thought. It never deletes and never decides. */
class JunkScanner(private val io: CoroutineDispatcher = Dispatchers.IO, private val isOutdated: (apk: String) -> Boolean) {

    /** Large files and installers whose app is there already, in the same version or a newer one. */
    suspend fun quick(files: List<FileEntry>): JunkReport = withContext(io) {
        val seen = files.filterNot { it.isDirectory || it.isTuckedAway }
        JunkReport(
            large = seen.filter { it.size > LARGE }.sortedByDescending { it.size },
            installers = seen.filter { it.kind == FileKind.App && it.extension == "apk" }.filter { ensureActive(); isOutdated(it.path) }.sortedByDescending { it.size },
        )
    }

    /**
     * Files with the same content, the oldest of each group first. Comparing costs reading, so it goes from cheap to
     * dear: same size, same first 64 KB, same SHA-256 of everything.
     */
    suspend fun duplicates(files: List<FileEntry>, onRead: (FileEntry) -> Unit = {}): List<List<FileEntry>> = withContext(io) {
        suspend fun List<List<FileEntry>>.split(limit: Long) = flatMap { group ->
            group.groupBy { file -> onRead(file); digest(file, limit) }.filterKeys { it != null }.values.filter { it.size > 1 }
        }
        files.filter { !it.isDirectory && it.size > 0 && !it.isTuckedAway }.groupBy { it.size }.values.filter { it.size > 1 }
            .split(HEAD).split(Long.MAX_VALUE)
            .map { group -> group.sortedWith(compareBy(FileEntry::modifiedAt, { it.path.length }, { it.path })) }
            .sortedByDescending { it.first().size * (it.size - 1) }
    }

    private suspend fun digest(file: FileEntry, limit: Long): String? {
        val hash = MessageDigest.getInstance("SHA-256")
        var left = limit
        try {
            File(file.path).inputStream().use { input ->
                val buffer = ByteArray(HEAD.toInt())
                while (left > 0) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer, 0, minOf(left, HEAD).toInt())
                    if (count < 0) break
                    hash.update(buffer, 0, count)
                    left -= count
                }
            }
        } catch (_: IOException) {
            return null
        }
        return hash.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val LARGE = 200_000_000L
        const val HEAD = 64 * 1024L
    }
}

/** In a hidden folder: caches of apps, nothing the user has put there. */
val FileEntry.isTuckedAway get() = "/." in path

/** [selected] after a tap on [path]. At least one file of every group stays unselected, so that no content can get lost. */
fun List<List<FileEntry>>.selectable(selected: Set<String>, path: String): Set<String> {
    if (path in selected) return selected - path
    val group = firstOrNull { group -> group.any { it.path == path } } ?: return selected
    return if (group.count { it.path !in selected } > 1) selected + path else selected
}

/** Everything but the oldest file of each group. */
fun List<List<FileEntry>>.allCopies(): Set<String> = flatMap { group -> group.drop(1).map { it.path } }.toSet()
