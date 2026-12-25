package id.rak.app.data.music

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.LruCache
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer
import java.io.File

/** The picture inside an audio file, or else the one lying next to it. */
data class Cover(val path: String, val modifiedAt: Long = 0)

class CoverFetcher(private val cover: Cover, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult? {
        val bytes = embedded(cover.path) ?: beside(cover.path)?.readBytes()
        if (bytes == null) {
            NoPicture.remember(cover)
            return null
        }
        return SourceFetchResult(ImageSource(Buffer().write(bytes), options.fileSystem), mimeType = null, DataSource.DISK)
    }

    private fun embedded(path: String): ByteArray? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            retriever.embeddedPicture
        } catch (_: RuntimeException) { // how this class says "cannot read it"
            null
        } finally {
            retriever.release()
        }
    }

    private fun beside(path: String): File? {
        val folder = File(path).parentFile ?: return null
        return NAMES.firstNotNullOfOrNull { name -> File(folder, name).takeIf { it.isFile } }
    }

    class Factory : Fetcher.Factory<Cover> {
        override fun create(data: Cover, options: Options, imageLoader: ImageLoader) = CoverFetcher(data, options)
    }

    class Key : Keyer<Cover> {
        override fun key(data: Cover, options: Options) = "cover:${data.path}@${data.modifiedAt}"
    }

    private companion object {
        val NAMES = listOf("cover", "folder", "Cover", "Folder", "front", "album").flatMap { listOf("$it.jpg", "$it.png", "$it.jpeg") }
    }
}

/** Most music without a picture never gets one. Looking for it again on every scroll would open the file each time. */
object NoPicture {
    private val known = LruCache<Cover, Unit>(4_000)

    fun isKnown(cover: Cover) = known.get(cover) != null

    internal fun remember(cover: Cover) {
        known.put(cover, Unit)
    }
}

/** Player colours per cover, kept for the covers seen last. */
class CoverColors(private val context: Context, private val loader: () -> ImageLoader) {
    private class Answer(val colors: PlayerColors?)

    private val known = LruCache<Cover, Answer>(64)

    /** Null when there is no picture. */
    suspend fun of(cover: Cover): PlayerColors? {
        known.get(cover)?.let { return it.colors }
        return withContext(Dispatchers.Default) {
            val request = ImageRequest.Builder(context).data(cover).size(64).allowHardware(false).build()
            val bitmap: Bitmap? = (loader().execute(request) as? SuccessResult)?.image?.toBitmap()
            val colors = bitmap?.let {
                val pixels = IntArray(it.width * it.height)
                it.getPixels(pixels, 0, it.width, 0, 0, it.width, it.height)
                playerColorsOf(pixels)
            }
            known.put(cover, Answer(colors))
            colors
        }
    }
}
