package id.rak.app.data.storage

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Knows whether the app inside an APK file is on the phone already. Reading an APK is slow, so what is inside is remembered. */
class ApkVersions(private val context: Context) {
    private data class Content(val modifiedAt: Long, val app: String?, val version: Long)
    private val read = ConcurrentHashMap<String, Content>()

    /** True when the installed version is the same or newer, so the file has nothing left to give. */
    fun isOutdated(path: String): Boolean {
        val modifiedAt = File(path).lastModified()
        val content = read[path]?.takeIf { it.modifiedAt == modifiedAt } ?: open(path, modifiedAt).also { read[path] = it }
        val app = content.app ?: return false
        return try {
            PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(app, 0)) >= content.version
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun open(path: String, modifiedAt: Long): Content {
        val info = context.packageManager.getPackageArchiveInfo(path, 0)
        return Content(modifiedAt, info?.packageName, info?.let(PackageInfoCompat::getLongVersionCode) ?: 0)
    }
}
