package id.rak.app.data.files

import android.os.Build
import android.os.FileObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private const val REFRESH_MILLIS = 300L

private const val FOLDER_CHANGES = FileObserver.CREATE or FileObserver.DELETE or FileObserver.MOVED_FROM or FileObserver.MOVED_TO or
    FileObserver.CLOSE_WRITE or FileObserver.ATTRIB or FileObserver.DELETE_SELF or FileObserver.MOVE_SELF

class FileRepository {

    /** The folder now and after every change, at most about three times a second however busy the folder is. */
    fun watch(path: String): Flow<Listing> = callbackFlow {
        val observer = observe(path) { trySend(Unit) }
        observer.startWatching()
        send(Unit)
        awaitClose { observer.stopWatching() }
    }.conflate().transform {
        emit(list(path))
        delay(REFRESH_MILLIS)
    }.distinctUntilChanged().flowOn(Dispatchers.IO)

    private fun observe(path: String, onChange: () -> Unit): FileObserver =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            object : FileObserver(File(path), FOLDER_CHANGES) {
                override fun onEvent(event: Int, name: String?) = onChange()
            }
        } else {
            @Suppress("DEPRECATION")
            object : FileObserver(path, FOLDER_CHANGES) {
                override fun onEvent(event: Int, name: String?) = onChange()
            }
        }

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
