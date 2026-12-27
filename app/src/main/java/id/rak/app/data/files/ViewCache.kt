package id.rak.app.data.files

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Copies of files from elsewhere, for a look in other apps. Not the owner's files: Android may clear them at any time, and utiefile does when they get too many. */
class ViewCache(private val dir: File, private val limitBytes: Long = 500_000_000) {

    /** Where the copy of this version of a file belongs. The folder is there, the file only if it was fetched before. */
    fun place(id: String, modifiedAt: Long, name: String): File = dir.resolve("$id-$modifiedAt").also { it.mkdirs() }.resolve(usableName(name))

    /** Fetches a copy with [load], which gets a file to write to. An unfinished one never looks like a copy. False when it could not be kept. */
    suspend fun fetch(copy: File, bytes: Long, load: suspend (File) -> Unit): Boolean = withContext(Dispatchers.IO) {
        makeRoom(bytes)
        copy.parentFile?.mkdirs()
        val part = File("${copy.path}.part")
        load(part)
        part.renameTo(copy)
    }

    /** Makes room for [bytes] by letting go of the oldest copies. */
    private fun makeRoom(bytes: Long) {
        val copies = dir.listFiles().orEmpty().sortedByDescending { it.lastModified() }
        var kept = bytes
        for (copy in copies) {
            kept += copy.walk().sumOf { if (it.isFile) it.length() else 0 }
            if (kept > limitBytes) copy.deleteRecursively()
        }
    }

    fun clear() { dir.deleteRecursively() }
}
