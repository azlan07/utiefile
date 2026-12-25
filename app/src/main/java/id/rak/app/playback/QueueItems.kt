package id.rak.app.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import id.rak.app.data.db.SongEntity
import id.rak.app.data.music.fileName
import kotlin.random.Random

private const val ORDER = "order"

/** Where the song stood before shuffling. */
internal val MediaItem.originalPosition: Int get() = mediaMetadata.extras?.getInt(ORDER) ?: 0

private fun orderExtras(position: Int) = Bundle().apply { putInt(ORDER, position) }

/** The address names the entry, not the file, see [QueueFiles]. The file name at its end helps to recognise the format. */
internal fun entryUri(id: String, path: String): Uri = Uri.Builder().scheme(ENTRY_SCHEME).authority(id).appendPath(path.fileName()).build()

internal const val ENTRY_SCHEME = "rak"

/** [song] is null for a file that is not in the library yet. */
internal fun queueItem(files: QueueFiles, path: String, song: SongEntity?, position: Int, title: String? = null): MediaItem {
    val id = files.register(path)
    val metadata = MediaMetadata.Builder()
        .setTitle(song?.title ?: title ?: titleOf(path))
        .setArtist(song?.artist).setAlbumTitle(song?.album).setDurationMs(song?.durationMs)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).setIsPlayable(true).setIsBrowsable(false)
        .setExtras(orderExtras(position))
        .build()
    return MediaItem.Builder().setMediaId(id).setUri(entryUri(id, path)).setMediaMetadata(metadata).build()
}

private fun titleOf(path: String) = Uri.decode(path.fileName()).substringBeforeLast('.').ifEmpty { path.fileName() }

/** The current song stays first, so that nothing that is still to come was already heard. */
internal fun <T> shuffledAround(items: List<T>, current: Int, random: Random = Random): List<T> =
    if (current !in items.indices) items.shuffled(random) else listOf(items[current]) + (items.subList(0, current) + items.subList(current + 1, items.size)).shuffled(random)
