package id.rak.app

import android.content.Context
import android.os.SystemClock
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import id.rak.app.core.Permissions
import id.rak.app.data.db.RakDatabase
import id.rak.app.data.files.Disk
import id.rak.app.data.files.FileOperator
import id.rak.app.data.files.FileRepository
import id.rak.app.data.files.FolderViews
import id.rak.app.data.files.MediaIndex
import id.rak.app.data.files.OperationManager
import id.rak.app.data.files.OperationService
import id.rak.app.data.files.PathChange
import id.rak.app.data.files.TrashCleanupJob
import id.rak.app.data.files.TrashRepository
import id.rak.app.data.prefs.SettingsRepository
import id.rak.app.data.storage.StorageRepository
import id.rak.app.data.storage.Volumes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything that lives as long as the process. Built by hand: the app is small enough without a DI framework. */
class AppContainer(private val context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val permissions = Permissions(context)
    val storage = StorageRepository(context)
    val volumes = Volumes(context)
    val settings = SettingsRepository(
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        ) { context.preferencesDataStoreFile("settings") },
    )
    private val database by lazy { RakDatabase.open(context) }
    private val mediaIndex = MediaIndex(context)

    val disk = Disk({ volumes.all().map { it.path } }, { volumes.all().filter { it.readOnly }.map { it.path } })
    val files = FileRepository()
    val folderViews by lazy { FolderViews(database.folderViews()) }
    val trash by lazy { TrashRepository(database.trash(), disk, ::filesChanged) }
    val operator by lazy { FileOperator(disk, trash, ::filesChanged) }
    val operations = OperationManager(scope, ::filesChanged, onStart = { OperationService.start(context) }, clock = SystemClock::elapsedRealtime)

    /** Every change Rak makes to a file ends up here, whoever made it. */
    private suspend fun filesChanged(changes: List<PathChange>) = mediaIndex.update(changes)

    private var tidied = false

    /** Once per process, as soon as files may be touched and before the first operation can start. */
    fun tidyUp() {
        if (tidied) return
        tidied = true
        TrashCleanupJob.schedule(context)
        scope.launch {
            withContext(Dispatchers.IO) { disk.clearParts() }
            trash.cleanUp()
        }
    }
}
