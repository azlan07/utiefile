package id.rak.app.data.storage

import android.app.usage.StorageStatsManager
import android.content.Context
import android.os.storage.StorageManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

data class Space(val total: Long, val free: Long) {
    val used get() = total - free
}

class StorageRepository(private val context: Context, private val io: CoroutineDispatcher = Dispatchers.IO) {

    /** A card or USB drive. Android's own statistics only cover the internal memory. */
    suspend fun of(volume: Volume): Space = withContext(io) { File(volume.path).let { Space(it.totalSpace, it.usableSpace) } }

    /** Same numbers as Android's storage settings: the total includes the system. Null when it cannot be read. */
    suspend fun internal(): Space? = withContext(io) {
        val stats = context.getSystemService(StorageStatsManager::class.java)
        try {
            Space(stats.getTotalBytes(StorageManager.UUID_DEFAULT), stats.getFreeBytes(StorageManager.UUID_DEFAULT))
        } catch (_: IOException) {
            null
        }
    }
}
