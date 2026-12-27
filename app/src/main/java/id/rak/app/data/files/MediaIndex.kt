package id.rak.app.data.files

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Tells Android's media index what moved, so that galleries, other players and utiefile's own library follow. */
class MediaIndex(private val context: Context) {

    suspend fun update(changes: List<PathChange>) = withContext(Dispatchers.IO) {
        val gone = changes.mapNotNull { it.from }
        val paths = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            gone + changes.mapNotNull { it.to } // the scanner walks folders and forgets missing paths by itself
        } else {
            gone.forEach(::forget)
            changes.mapNotNull { it.to }.flatMap { path -> File(path).walkTopDown().filter { it.isFile }.map { it.path } }
        }
        if (paths.isNotEmpty()) MediaScannerConnection.scanFile(context, paths.distinct().toTypedArray(), null, null)
    }

    private fun forget(path: String) {
        if (File(path).exists()) return // the index row must not take a real file with it
        val files = MediaStore.Files.getContentUri("external")
        @Suppress("DEPRECATION") val column = MediaStore.Files.FileColumns.DATA
        context.contentResolver.delete(files, "$column = ? OR substr($column, 1, ${path.length + 1}) = ?", arrayOf(path, "$path/"))
    }
}
