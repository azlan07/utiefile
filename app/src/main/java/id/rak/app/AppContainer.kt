package id.rak.app

import android.content.Context
import android.os.SystemClock
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import coil3.SingletonImageLoader
import id.rak.app.core.Permissions
import id.rak.app.data.shrink.ShrinkTool
import id.rak.app.data.db.RakDatabase
import id.rak.app.data.files.Disk
import id.rak.app.data.files.FileCatalog
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.FileOperator
import id.rak.app.data.files.FileRepository
import id.rak.app.data.files.FolderViews
import id.rak.app.data.files.MediaIndex
import id.rak.app.data.files.MediaStoreFiles
import id.rak.app.data.files.NewFiles
import id.rak.app.data.files.OperationManager
import id.rak.app.data.files.OperationService
import id.rak.app.data.files.PathChange
import id.rak.app.data.files.RecentFiles
import id.rak.app.data.files.TrashCleanupJob
import id.rak.app.data.files.TrashRepository
import id.rak.app.data.music.CoverColors
import id.rak.app.data.music.MediaStoreAudio
import id.rak.app.data.music.MusicRepository
import id.rak.app.data.music.PlaylistRepository
import id.rak.app.data.music.Waveforms
import id.rak.app.data.prefs.SettingsRepository
import id.rak.app.data.storage.ApkVersions
import id.rak.app.data.storage.Cleaner
import id.rak.app.data.storage.JunkScanner
import id.rak.app.data.storage.StorageRepository
import id.rak.app.data.storage.UsageRepository
import id.rak.app.data.storage.Volumes
import id.rak.app.data.vault.Vault
import id.rak.app.playback.PlaybackController
import id.rak.app.playback.QueueFiles
import id.rak.app.playback.QueueStore
import id.rak.app.playback.SleepTimer
import id.rak.app.playback.sound.SoundControl
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything that lives as long as the process. Built by hand: the app is small enough without a DI framework. */
class AppContainer(private val context: Context, private val outside: Outside) {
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
    private val fileExists = { path: String -> File(path).exists() }

    val disk = Disk({ volumes.all().map { it.path } }, { volumes.all().filter { it.readOnly }.map { it.path } })
    val files = FileRepository()
    val folderViews by lazy { FolderViews(database.folderViews()) }
    val trash by lazy { TrashRepository(database.trash(), disk, ::filesChanged) }
    val operator by lazy { FileOperator(disk, trash, ::filesChanged) }
    val shrinker = ShrinkTool(disk, { trash }, smallName = { context.getString(R.string.shrink_name, it) })
    val operations = OperationManager(scope, ::filesChanged, onStart = { OperationService.start(context) }, clock = SystemClock::elapsedRealtime)

    val catalog by lazy { FileCatalog(MediaStoreFiles(context) { volumes.all().map { it.path } }, disk, scope) }
    val recents by lazy { RecentFiles(database.recents()) }
    val newFiles by lazy { NewFiles(catalog.state, scope) }
    val usage by lazy {
        val store = PreferenceDataStoreFactory.create(corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }) { context.preferencesDataStoreFile("usage") }
        UsageRepository(catalog.state, trash.entries, store, volumes.primaryPath)
    }
    val cleaner by lazy { Cleaner(catalog.state, JunkScanner(isOutdated = ApkVersions(context)::isOutdated), scope) }

    val music by lazy { MusicRepository(database.songs(), MediaStoreAudio(context), fileExists) }
    val playlists by lazy { PlaylistRepository(database.playlists(), music.songs) }
    val waveforms by lazy { Waveforms(database.waveforms()) }
    val coverColors = CoverColors(context) { SingletonImageLoader.get(context) }
    val queueFiles = QueueFiles()
    val sleepTimer = SleepTimer(scope, SystemClock::elapsedRealtime)
    val addresses get() = outside.addresses
    /** Chosen for the page that hands them to other devices. */
    var sending: List<FileEntry> = emptyList()
    /** Chosen to be locked. */
    var locking: List<FileEntry> = emptyList()
    val vault by lazy { Vault(disk, volumes::primaryPath, operator, outside.deviceLock, context.filesDir, context.cacheDir.resolve("vault"), scope, SystemClock::elapsedRealtime) }
    val deviceLock get() = outside.deviceLock
    val sound by lazy { SoundControl(settings, scope) }
    val queueStore by lazy {
        val place = PreferenceDataStoreFactory.create(corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }) { context.preferencesDataStoreFile("playback") }
        QueueStore(database.queue(), place, fileExists)
    }
    val playback by lazy { PlaybackController(music, queueFiles, scope) { PlaybackController.connect(context) } }

    val cloud by lazy { CloudContainer(context, outside, database, operations, operator, disk) { volumes.primaryPath } }

    /** Every change utiefile makes to a file ends up here, whoever made it. The player comes first: it must never look for a file that has moved on. */
    private suspend fun filesChanged(changes: List<PathChange>) {
        queueFiles.onPathsChanged(changes)
        queueStore.onPathsChanged(changes)
        music.onPathsChanged(changes)
        recents.onPathsChanged(changes)
        catalog.onPathsChanged(changes)
        mediaIndex.update(changes)
    }

    private var tidied: Job? = null

    /** Once per process, as soon as files may be touched and before the first operation can start. */
    fun tidyUp(): Job = tidied ?: scope.launch {
        TrashCleanupJob.schedule(context)
        withContext(Dispatchers.IO) { disk.clearParts(); vault.clearViews() }
        trash.cleanUp()
        cloud.resumeTransfers() // not before the leftovers are gone
    }.also { tidied = it }
}
