package id.rak.app

import android.os.FileObserver
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowFileObserver
import java.nio.file.WatchService

/**
 * Robolectric's own version never lets go of a folder, also when it is told to. Linux allows 128 watchers per user, and beyond
 * that no screen with files gets out of loading. Used by all tests, see robolectric.properties.
 */
@Implements(FileObserver::class)
class ReleasingFileObserver : ShadowFileObserver() {
    @Implementation
    override fun stopWatching() {
        super.stopWatching()
        val service = ShadowFileObserver::class.java.getDeclaredField("watchService").apply { isAccessible = true }
        (service.get(this) as WatchService).close()
    }
}
