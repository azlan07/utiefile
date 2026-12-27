package id.rak.app.core

import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_AUDIO
import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings

/** Android 17 calls it ACCESS_LOCAL_NETWORK and shows it as "nearby devices". */
const val NEARBY = "android.permission.ACCESS_LOCAL_NETWORK"
private const val ANDROID_17 = 37

/** What the app may read right now. The user can change it at any time, so never cache it across a resume. */
data class Access(val files: Boolean, val audio: Boolean)

/** Hides the three storage permission models: runtime (8 to 10), all files (11+), media audio (13+). */
class Permissions(private val context: Context) {

    /** Empty on Android 11 and later, where file access is granted on a system screen instead. */
    val fileRuntimePermissions: List<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) emptyList() else listOf(READ_EXTERNAL_STORAGE, WRITE_EXTERNAL_STORAGE)

    val audioPermission: String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) READ_MEDIA_AUDIO else READ_EXTERNAL_STORAGE

    fun current(): Access {
        val files = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            fileRuntimePermissions.all(::isGranted)
        }
        return Access(files = files, audio = files || isGranted(audioPermission))
    }

    /** Other devices on the same Wi-Fi. Until Android 16 everyone with internet access may talk to them. */
    val nearby: Boolean get() = Build.VERSION.SDK_INT < ANDROID_17 || isGranted(NEARBY)

    /** Best screen first. Some phones lack the per-app one, so callers try them in order. */
    fun allFilesScreens(): List<Intent> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            listOf(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, packageUri),
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                appSettings(),
            )
        } else {
            listOf(appSettings())
        }

    fun appSettings() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)

    private val packageUri get() = Uri.fromParts("package", context.packageName, null)

    private fun isGranted(permission: String) = context.checkSelfPermission(permission) == PERMISSION_GRANTED
}
