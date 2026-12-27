package id.rak.app

import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_AUDIO
import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import android.app.AppOpsManager
import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Build
import android.os.Process
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import id.rak.app.playback.PlaybackService
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowEnvironment
import java.io.File

/** Plays the part of the system's permission screens. */
object TestAccess {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    /**
     * Robolectric starts without shared storage and with every app op allowed; a real phone does neither.
     * It also answers a bind with a nameless service, which Media3 cannot take. Unless a test brings the
     * [player], the service cannot be reached, as on a phone that refuses to start it.
     */
    fun freshInstall(player: Boolean = false) {
        if (!player) shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        ShadowEnvironment.addExternalDir("sdcard")
        // Its folders are cached per process, but every test has new ones.
        FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.let { (it.get(null) as MutableMap<*, *>).clear() }
        setFiles(false)
        setAudio(false)
        readOnePicture()
    }

    /**
     * Robolectric's picture reader looks up its Java classes with the first picture. When that picture is given up halfway,
     * as a preview does that is closed at once, the lookup is interrupted and takes the whole test process down.
     */
    private fun readOnePicture() {
        if (Build.VERSION.SDK_INT < 28) return
        val file = File.createTempFile("satu", ".png", app.cacheDir)
        try {
            file.outputStream().use { createBitmap(1, 1).compress(Bitmap.CompressFormat.PNG, 100, it) }
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file))
        } finally {
            file.delete()
        }
    }

    fun setFiles(granted: Boolean) {
        if (Build.VERSION.SDK_INT >= 30) {
            shadowOf(app.getSystemService(AppOpsManager::class.java)).setMode(
                "android:manage_external_storage", Process.myUid(), app.packageName,
                if (granted) AppOpsManager.MODE_ALLOWED else AppOpsManager.MODE_ERRORED,
            )
        } else {
            set(granted, READ_EXTERNAL_STORAGE, WRITE_EXTERNAL_STORAGE)
        }
    }

    fun setAudio(granted: Boolean) =
        set(granted, if (Build.VERSION.SDK_INT >= 33) READ_MEDIA_AUDIO else READ_EXTERNAL_STORAGE)

    private fun set(granted: Boolean, vararg permissions: String) =
        if (granted) shadowOf(app).grantPermissions(*permissions) else shadowOf(app).denyPermissions(*permissions)
}
