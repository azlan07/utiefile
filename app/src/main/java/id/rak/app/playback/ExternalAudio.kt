package id.rak.app.playback

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** What another app wants to hear. [address] is a path if at all possible, because then the song is in the library and survives a restart. */
data class ExternalAudio(val address: String, val title: String?)

/** Null for anything but a file or a content address: other apps can send whatever they like. */
suspend fun externalAudio(context: Context, uri: Uri): ExternalAudio? = withContext(Dispatchers.IO) {
    when (uri.scheme) {
        ContentResolver.SCHEME_FILE -> uri.path?.takeIf(::readable)?.let { ExternalAudio(it, null) }
        ContentResolver.SCHEME_CONTENT -> {
            val path = context.column(uri, MediaStore.MediaColumns.DATA)?.takeIf(::readable)
            ExternalAudio(path ?: uri.toString(), context.column(uri, OpenableColumns.DISPLAY_NAME)?.substringBeforeLast('.'))
        }
        else -> null
    }
}

private fun readable(path: String) = File(path).let { it.isFile && it.canRead() }

private fun Context.column(uri: Uri, name: String): String? = try {
    contentResolver.query(uri, arrayOf(name), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) it.getString(0) else null }
} catch (_: RuntimeException) { // providers answer an unknown column, or a missing permission, in many ways
    null
}
