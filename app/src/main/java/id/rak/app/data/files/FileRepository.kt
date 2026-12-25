package id.rak.app.data.files

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class FileRepository {

    suspend fun list(path: String): Listing = withContext(Dispatchers.IO) {
        val folder = File(path)
        if (!folder.isDirectory) return@withContext Listing.Missing
        val names = folder.list() ?: return@withContext Listing.Unreadable
        val entries = ArrayList<FileEntry>(names.size)
        for (name in names) {
            if (name == TRASH_DIR) continue
            ensureActive()
            try { entries += entryOf(File(folder, name).toPath()) } catch (_: IOException) { /* deleted while listing */ }
        }
        Listing.Ready(entries)
    }

    /** Null when the folder cannot be read. */
    suspend fun childCount(path: String, showHidden: Boolean): Int? = withContext(Dispatchers.IO) {
        File(path).list()?.count { it != TRASH_DIR && (showHidden || !it.startsWith('.')) }
    }
}
