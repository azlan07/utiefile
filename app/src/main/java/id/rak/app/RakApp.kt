package id.rak.app

import android.app.Application
import androidx.annotation.VisibleForTesting
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.video.VideoFrameDecoder
import id.rak.app.data.files.OperationService
import id.rak.app.data.music.CoverFetcher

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
        }.build()
}
