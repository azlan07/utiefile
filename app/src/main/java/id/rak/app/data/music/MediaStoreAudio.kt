package id.rak.app.data.music

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore.Audio.Media
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** One audio file as Android's media index knows it. */
data class AudioFile(
    val path: String, val mediaId: Long, val title: String?, val artist: String?, val album: String?, val albumId: Long?,
    val track: Int?, val durationMs: Long, val sizeBytes: Long, val addedAt: Long, val modifiedAt: Long,
)

interface AudioSource {
    /** Null when the index cannot be read, for example without permission. That is not the same as "no songs". */
    fun scan(): List<AudioFile>?

    /** Emits whenever something in the index changed. */
    val changes: Flow<Unit>
}

class MediaStoreAudio(private val context: Context) : AudioSource {

    override fun scan(): List<AudioFile>? = try {
        context.contentResolver.query(COLLECTION, COLUMNS, null, null, null)?.use { row ->
            buildList(row.count) {
                while (row.moveToNext()) {
                    val path = row.getString(1) ?: continue
                    if ("/$TRASH/" in path) continue
                    add(
                        AudioFile(
                            path, mediaId = row.getLong(0), title = row.getString(2), artist = row.getString(3).known(), album = row.getString(4).known(),
                            albumId = row.getLong(5).takeIf { it > 0 }, track = row.getInt(6).takeIf { it > 0 }, durationMs = row.getLong(7),
                            sizeBytes = row.getLong(8), addedAt = row.getLong(9) * 1000, modifiedAt = row.getLong(10) * 1000,
                        ),
                    )
                }
            }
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

    /** The index writes this word for a missing tag. */
    private fun String?.known() = this?.trim()?.takeUnless { it.isEmpty() || it == "<unknown>" }

    companion object {
        private const val TRASH = ".RakTrash"
        private val COLLECTION: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Media.getContentUri("external") else Media.EXTERNAL_CONTENT_URI
        @Suppress("DEPRECATION") // Rak has access to all files, so paths are what it works with
        private val COLUMNS = arrayOf(
            Media._ID, Media.DATA, Media.TITLE, Media.ARTIST, Media.ALBUM, Media.ALBUM_ID, Media.TRACK, Media.DURATION, Media.SIZE, Media.DATE_ADDED, Media.DATE_MODIFIED,
        )

        /** What another app sends when it opens an audio file from the index. */
        fun uriOf(mediaId: Long): Uri = ContentUris.withAppendedId(COLLECTION, mediaId)
    }
}
