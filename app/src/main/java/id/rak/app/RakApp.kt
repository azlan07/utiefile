package id.rak.app

import android.app.Application
import androidx.annotation.VisibleForTesting
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.video.VideoFrameDecoder
import id.rak.app.data.files.OperationService
import id.rak.app.data.music.CoverFetcher
import okio.Path.Companion.toOkioPath

class RakApp : Application(), SingletonImageLoader.Factory {
    val container by lazy { AppContainer(this, outside()) }

    @VisibleForTesting var outside: () -> Outside = { Outside(this) }

    override fun onCreate() {
        super.onCreate()
        OperationService.createChannels(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context).components {
            add(VideoFrameDecoder.Factory()); add(CoverFetcher.Factory()); add(CoverFetcher.Key())
            add(OkHttpNetworkFetcherFactory(callFactory = { container.cloud.http.client })) // SECURITY §5: no pictures from other hosts
        }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, PICTURES_IN_MEMORY).build() }
            .diskCache { DiskCache.Builder().directory(cacheDir.resolve("image_cache").toOkioPath()).maxSizeBytes(PICTURES_ON_DISK).build() }
            .build()

    private companion object {
        /** The share of the app's memory for thumbnails, roughly a hundred of them. The rest stays for the music. */
        const val PICTURES_IN_MEMORY = 0.15
        /** Only pictures from Immich are kept there; those of the phone's own files are quick to make again. */
        const val PICTURES_ON_DISK = 100L * 1024 * 1024
    }
}
