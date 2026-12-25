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
        val bytes = embedded(cover.path) ?: beside(cover.path)?.readBytes() ?: return null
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

/** Player colours per cover, kept for the covers seen last. */
class CoverColors(private val context: Context, private val loader: () -> ImageLoader) {
    private val known = LruCache<Cover, PlayerColors>(64)

    /** [PlayerColors.Default] when there is no picture. */
    suspend fun of(cover: Cover): PlayerColors = known.get(cover) ?: withContext(Dispatchers.Default) {
        val request = ImageRequest.Builder(context).data(cover).size(64).allowHardware(false).build()
        val bitmap: Bitmap? = (loader().execute(request) as? SuccessResult)?.image?.toBitmap()
        val colors = if (bitmap == null) {
            PlayerColors.Default
        } else {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            playerColorsOf(pixels)
        }
        colors.also { known.put(cover, it) }
    }
}
