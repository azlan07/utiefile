package id.rak.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.ComponentInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Reads the merged manifest, so permissions pulled in by a dependency fail here too. */
@RunWith(RobolectricTestRunner::class)
class ManifestTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun requestedPermissions(): Set<String> =
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty()
            // androidx.core declares this one for the app's own private broadcasts.
            .filterNot { it == "${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" }
            .map { it.removePrefix("android.permission.") }
            .toSet()

    private val always = setOf(
        "MANAGE_EXTERNAL_STORAGE", "READ_MEDIA_AUDIO",
        "POST_NOTIFICATIONS", "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_DATA_SYNC", "FOREGROUND_SERVICE_MEDIA_PLAYBACK", "WAKE_LOCK",
        "REQUEST_INSTALL_PACKAGES", "QUERY_ALL_PACKAGES", "INTERNET", "ACCESS_NETWORK_STATE", "ACCESS_LOCAL_NETWORK", "USE_BIOMETRIC",
    )

    // The system hides permissions whose maxSdkVersion has passed, so each range has its own list.
    @Test
    @Config(sdk = [26, 29])
    fun `requests exactly these permissions on Android 8 to 10`() = assertEquals(
        always + setOf("READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE"),
        requestedPermissions(),
    )

    @Test
    @Config(sdk = [30])
    fun `requests exactly these permissions on Android 11`() = assertEquals(
        always + setOf("READ_EXTERNAL_STORAGE"),
        requestedPermissions(),
    )

    @Test
    @Config(sdk = [34, 36])
    fun `requests exactly these permissions on Android 14 and later`() = assertEquals(
        always,
        requestedPermissions(),
    )

    @Test
    fun `app data is never backed up`() {
        assertEquals(0, context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    }

    @Test
    fun `only the launcher activity is exported by the app itself`() {
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or
                PackageManager.GET_RECEIVERS or PackageManager.GET_PROVIDERS,
        )
        val exported = listOf<Array<out ComponentInfo>?>(info.activities, info.services, info.receivers, info.providers)
            .flatMap { it.orEmpty().toList() }
            .filter { it.exported && it.name.startsWith("id.rak.app") }
            .map { it.name }
        assertEquals(listOf("id.rak.app.MainActivity"), exported)
        assertTrue(context.applicationInfo.name.endsWith("RakApp"))
    }
}
