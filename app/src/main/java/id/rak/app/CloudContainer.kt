package id.rak.app

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import coil3.SingletonImageLoader
import id.rak.app.data.cloud.AndroidNetworks
import id.rak.app.data.cloud.CloudFiles
import id.rak.app.data.cloud.CloudHttp
import id.rak.app.data.cloud.NetworkMonitor
import id.rak.app.data.cloud.TransferJob
import id.rak.app.data.cloud.TransferQueue
import id.rak.app.data.cloud.drive.DRIVE
import id.rak.app.data.cloud.drive.DRIVE_HOST
import id.rak.app.data.cloud.drive.DriveApi
import id.rak.app.data.cloud.drive.DriveAuth
import id.rak.app.data.cloud.drive.DriveRepository
import id.rak.app.data.cloud.drive.DriveTransfers
import id.rak.app.data.cloud.drive.GoogleAccess
import id.rak.app.data.cloud.drive.PlayGoogleAccess
import id.rak.app.data.cloud.immich.IMMICH
import id.rak.app.data.cloud.immich.ImmichApi
import id.rak.app.data.cloud.immich.ImmichConnector
import id.rak.app.data.cloud.immich.ImmichTransfers
import id.rak.app.data.cloud.immich.Tailscale
import id.rak.app.data.cloud.immich.TailscaleBridge
import id.rak.app.data.db.RakDatabase
import id.rak.app.data.files.Disk
import id.rak.app.data.files.FileOperator
import id.rak.app.data.files.Hold
import id.rak.app.data.files.OperationManager
import id.rak.app.data.files.ViewCache
import id.rak.app.data.prefs.CloudSettings
import id.rak.app.data.prefs.SecretStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** What tests replace: everything that is not utiefile. */
open class Outside(private val context: Context) {
    open val google: GoogleAccess by lazy { PlayGoogleAccess(context) }
    open val driveAt: HttpUrl = "https://$DRIVE_HOST/".toHttpUrl()
    open val networks: NetworkMonitor by lazy { AndroidNetworks(context) }
    open val tailscale: Tailscale by lazy { TailscaleBridge(context) }
    open val secrets: SecretStore by lazy { SecretStore() }
}

/** The part of [AppContainer] for Google Drive and Immich. Nothing here wakes up before one of them is used. */
class CloudContainer(private val context: Context, val outside: Outside, database: RakDatabase, operations: OperationManager, operator: FileOperator, disk: Disk, private val phone: () -> String) {
    val settings = CloudSettings(
        PreferenceDataStoreFactory.create(corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }) { context.preferencesDataStoreFile("cloud") }, outside.secrets,
    )
    val networks get() = outside.networks

    val driveAuth by lazy { DriveAuth(outside.google, settings, outside.driveAt) }
    val immichLink: ImmichConnector by lazy {
        ImmichConnector(settings, networks, outside.tailscale, { url, timeout -> http.probe(url, timeout) }, { immichApi.check() }, ::mayReachHome, SystemClock::elapsedRealtime)
    }
    val http: CloudHttp by lazy { CloudHttp(listOf(driveAuth, immichLink)) }

    val driveApi by lazy { DriveApi(http) }
    val drive by lazy { DriveRepository(driveApi, database.cloud()) }
    private val driveTransfers by lazy { DriveTransfers(driveApi, drive, database.cloud(), database.transfers(), operator) }
    val immichApi: ImmichApi by lazy { ImmichApi(http) }
    private val immichTransfers by lazy { ImmichTransfers(immichApi, settings, immichLink::version, phone) }
    private val queue by lazy {
        TransferQueue(database.transfers(), operations, operator, disk, listOf(driveTransfers, immichTransfers), ::holdOf, driveAuth::awaitSignIn, onWaiting = { TransferJob.schedule(context) })
    }
    val files by lazy { CloudFiles(drive, driveApi, driveTransfers, immichTransfers, queue, ViewCache(context.cacheDir.resolve("view")), phone) }

    private fun holdOf(service: String, upload: Boolean) = combine(networks.state, settings.immich) { network, immich ->
        when {
            !network.online -> Hold.Offline
            service == IMMICH && upload && immich.wifiOnly && !network.wifi -> Hold.NoWifi
            else -> null
        }
    }.distinctUntilChanged()

    suspend fun resumeTransfers() = queue.resume()

    /** False when Google could not be told that the access is over. */
    suspend fun disconnectDrive(): Boolean {
        queue.forget(DRIVE)
        val told = driveAuth.disconnect()
        drive.forget()
        files.forgetCopies()
        return told
    }

    suspend fun disconnectImmich() {
        queue.forget(IMMICH)
        settings.forgetImmich()
        immichLink.forget()
        val images = SingletonImageLoader.get(context)
        images.memoryCache?.clear()
        withContext(Dispatchers.IO) { images.diskCache?.clear() }
    }

    /** From Android 17 on, home networks need a permission that utiefile does not ask for (docs/DECISIONS.md). */
    private fun mayReachHome() = Build.VERSION.SDK_INT < ANDROID_17 || ContextCompat.checkSelfPermission(context, "android.permission.ACCESS_LOCAL_NETWORK") == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val ANDROID_17 = 37
    }
}
