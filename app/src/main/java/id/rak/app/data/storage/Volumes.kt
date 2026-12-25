package id.rak.app.data.storage

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager

data class Volume(
    val path: String,
    val removable: Boolean,
    /** The system's name, only useful to tell two cards apart. */
    val systemName: String,
    /** Before Android 11, plain file access to a card only reads. */
    val readOnly: Boolean = false,
)

/** Shared storage: the phone's own memory first, then cards and USB drives that are plugged in. */
class Volumes(private val context: Context) {

    /** The phone's own memory. */
    @Suppress("DEPRECATION") // the replacement does not work with plain paths
    val primaryPath: String = Environment.getExternalStorageDirectory().path

    fun all(): List<Volume> = mounted().ifEmpty { listOf(Volume(primaryPath, removable = false, systemName = "")) }

    private fun mounted(): List<Volume> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.getSystemService(StorageManager::class.java).storageVolumes
                .filter { it.state == Environment.MEDIA_MOUNTED || it.state == Environment.MEDIA_MOUNTED_READ_ONLY }
                .mapNotNull { volume -> volume.directory?.let { Volume(it.path, volume.isRemovable, volume.getDescription(context).orEmpty(), volume.state == Environment.MEDIA_MOUNTED_READ_ONLY) } }
        } else {
            // The app's own folder on every card reveals where the card is mounted.
            context.getExternalFilesDirs(null).filterNotNull()
                .filter { Environment.getExternalStorageState(it) == Environment.MEDIA_MOUNTED }
                .map { it.path.substringBefore("/Android/") }.distinct()
                .map { Volume(it, removable = it != primaryPath, systemName = "", readOnly = it != primaryPath) }
        }.sortedBy { it.removable }
}
