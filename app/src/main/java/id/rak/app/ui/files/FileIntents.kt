package id.rak.app.ui.files

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import id.rak.app.data.files.FileEntry
import java.io.File

private const val UNKNOWN = "application/octet-stream"

/** Android versions differ in which of these they know. */
private val known = mapOf(
    "pdf" to "application/pdf", "apk" to "application/vnd.android.package-archive", "zip" to "application/zip",
    "txt" to "text/plain", "md" to "text/plain", "log" to "text/plain", "lrc" to "text/plain", "srt" to "text/plain",
    "csv" to "text/csv", "json" to "application/json", "html" to "text/html", "htm" to "text/html",
    "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png", "webp" to "image/webp", "heic" to "image/heic", "gif" to "image/gif",
    "mp4" to "video/mp4", "mkv" to "video/x-matroska", "webm" to "video/webm", "mov" to "video/quicktime",
    "mp3" to "audio/mpeg", "flac" to "audio/flac", "m4a" to "audio/mp4", "ogg" to "audio/ogg", "opus" to "audio/ogg", "wav" to "audio/x-wav",
    "epub" to "application/epub+zip",
)

fun mimeTypeOf(entry: FileEntry): String =
    known[entry.extension] ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(entry.extension) ?: UNKNOWN

/** Hands files to other apps. They get to read exactly these files, for as long as their screen is open. */
class FileIntents(private val context: Context) {

    fun view(entry: FileEntry): Intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri(entry), mimeTypeOf(entry))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    /** Another app from its beginning. */
    fun launch(packageName: String): Intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: throw ActivityNotFoundException()

    fun share(entries: List<FileEntry>): Intent {
        val uris = entries.map(::uri)
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.single())
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
        send.type = commonType(entries.map(::mimeTypeOf))
        // The share sheet reads the permission from the clip, not from the extra.
        send.clipData = ClipData.newRawUri("", uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, null)
    }

    /** False when no app on this phone can take it. */
    fun start(intent: () -> Intent): Boolean = try {
        context.startActivity(intent())
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: IllegalArgumentException) { // a place the FileProvider does not cover
        false
    }

    private fun uri(entry: FileEntry): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", File(entry.path))
}

/** "image/png" for only PNGs, "image/&#42;" for mixed pictures, "&#42;/&#42;" for the rest. */
internal fun commonType(types: List<String>): String {
    types.distinct().singleOrNull()?.let { return it }
    val group = types.map { it.substringBefore('/') }.distinct().singleOrNull() ?: "*"
    return "$group/*"
}
