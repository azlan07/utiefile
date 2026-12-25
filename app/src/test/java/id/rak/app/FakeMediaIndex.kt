package id.rak.app

import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore.Audio.Media
import org.robolectric.shadows.ShadowContentResolver
import java.io.File

/** Android's media index, holding whatever audio files lie on the shared storage at the moment it is asked. */
class FakeMediaIndex(private val root: File) : ContentProvider() {
    /** File name to artist and album. Everything else has no tags. */
    val tags = mutableMapOf<String, Pair<String, String>>()

    fun install() = ShadowContentResolver.registerProviderInternal("media", this)

    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?) = MatrixCursor(projection!!).apply {
        root.walk().filter { it.extension == "wav" }.sortedBy { it.path }.forEach { file ->
            val (artist, album) = tags[file.name] ?: (null to null)
            val row = mapOf(
                Media._ID to file.path.hashCode().toLong(), Media.DATA to file.path, Media.TITLE to file.nameWithoutExtension, Media.ARTIST to artist, Media.ALBUM to album,
                Media.ALBUM_ID to (album?.hashCode()?.toLong()?.and(0xFFFFFF) ?: 0), Media.TRACK to 0, Media.DURATION to 60_000L, Media.SIZE to file.length(),
                Media.DATE_ADDED to 1L, Media.DATE_MODIFIED to 1L,
            )
            addRow(projection.map { row[it] })
        }
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
}
