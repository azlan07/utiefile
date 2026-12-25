package id.rak.app.data.files

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.io.File

/** Android keeps a table of all files, not only of media. Reading it takes well under a second, walking all folders many. */
class MediaStoreFiles(private val context: Context, private val roots: () -> List<String>) : FileIndex {

    override fun read(): List<FileEntry>? = try {
        context.contentResolver.query(COLLECTION, COLUMNS, null, null, null)?.use { row ->
            val volumes = roots().toSet()
            val entries = ArrayList<FileEntry>(row.count)
            val untyped = mutableListOf<Int>()
            val parents = HashSet<String>()
            while (row.moveToNext()) {
                val path = row.getString(0) ?: continue
                if (path in volumes || "/$TRASH_DIR/" in "$path/") continue
                parents += path.substringBeforeLast('/')
                if (row.isNull(3)) untyped += entries.size
                entries += FileEntry(path, path.substringAfterLast('/'), isDirectory = false, row.getLong(1), row.getLong(2) * 1000)
            }
            // The table has no public column that tells folders apart. They never have a type, but on old versions some files have none either.
            for (at in untyped) entries[at].let { if (it.path in parents || File(it.path).isDirectory) entries[at] = it.copy(isDirectory = true, size = 0) }
            entries
        }
    } catch (_: SecurityException) {
        null
    }

    override val changes: Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        context.contentResolver.registerContentObserver(COLLECTION, true, observer)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }

    private companion object {
        val COLLECTION: Uri = MediaStore.Files.getContentUri("external")
        @Suppress("DEPRECATION") // Rak has access to all files, so paths are what it works with
        val COLUMNS = arrayOf(FileColumns.DATA, FileColumns.SIZE, FileColumns.DATE_MODIFIED, FileColumns.MIME_TYPE)
    }
}
