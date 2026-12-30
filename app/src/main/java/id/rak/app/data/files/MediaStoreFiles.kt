package id.rak.app.data.files

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import java.io.File
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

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
                if (path in volumes || isOwn(path)) continue
                parents += path.substringBeforeLast('/')
                if (row.isNull(3)) untyped += entries.size
                entries += FileEntry(path, path.substringAfterLast('/'), isDirectory = false, row.getLong(1), row.getLong(2) * 1000, addedAt = row.getLong(4) * 1000)
            }
            // The table has no public column that tells folders apart. They never have a type, but on old versions some files have none either.
            for (at in untyped) entries[at].let { if (it.path in parents || File(it.path).isDirectory) entries[at] = it.copy(isDirectory = true, size = 0) }
            entries
        }
    } catch (_: SecurityException) {
        null
    }

    override val changes: Flow<Unit> = context.contentResolver.changesOf(COLLECTION)

    private companion object {
        val COLLECTION: Uri = MediaStore.Files.getContentUri("external")
        @Suppress("DEPRECATION") // utiefile has access to all files, so paths are what it works with
        val COLUMNS = arrayOf(FileColumns.DATA, FileColumns.SIZE, FileColumns.DATE_MODIFIED, FileColumns.MIME_TYPE, FileColumns.DATE_ADDED)
    }
}

/** Listens from the moment it is collected, on the spot and not a little later. */
internal fun ContentResolver.changesOf(collection: Uri): Flow<Unit> = flow {
    val changed = Channel<Unit>(Channel.CONFLATED)
    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { changed.trySend(Unit) }
    }
    registerContentObserver(collection, true, observer)
    try { emitAll(changed) } finally { unregisterContentObserver(observer) }
}
