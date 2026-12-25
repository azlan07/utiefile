package id.rak.app.core

import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_AUDIO
import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import android.provider.Settings
import id.rak.app.TestAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class PermissionsTest {
    private val app = RuntimeEnvironment.getApplication()
    private val permissions = Permissions(app)

    @Before
    fun setUp() = TestAccess.freshInstall()

    @Test
    @Config(sdk = [26, 29, 30, 34, 36])
    fun `nothing is granted on a fresh install`() = assertEquals(Access(files = false, audio = false), permissions.current())

    @Test
    @Config(sdk = [26, 29, 30, 34, 36])
    fun `file access includes music`() {
        TestAccess.setFiles(true)
        assertEquals(Access(files = true, audio = true), permissions.current())
    }

    @Test
    @Config(sdk = [26, 29, 30, 34, 36])
    fun `music only leaves files closed`() {
        TestAccess.setAudio(true)
        assertEquals(Access(files = false, audio = true), permissions.current())
    }

    @Test
    @Config(sdk = [26, 29])
    fun `old Android needs both read and write`() {
        assertEquals(listOf(READ_EXTERNAL_STORAGE, WRITE_EXTERNAL_STORAGE), permissions.fileRuntimePermissions)
        shadowOf(app).grantPermissions(READ_EXTERNAL_STORAGE)
        assertEquals(false, permissions.current().files)
    }

    @Test
    @Config(sdk = [30, 34])
    fun `Android 11 and later use the all files screen for this app first`() {
        assertTrue(permissions.fileRuntimePermissions.isEmpty())
        val intents = permissions.allFilesScreens()
        assertEquals(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, intents.first().action)
        assertEquals("package:${app.packageName}", intents.first().dataString)
        // Some phones ship without the per-app screen.
        assertEquals(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION, intents[1].action)
    }

    @Test
    @Config(sdk = [30])
    fun `music permission before Android 13`() = assertEquals(READ_EXTERNAL_STORAGE, permissions.audioPermission)

    @Test
    @Config(sdk = [34])
    fun `music permission from Android 13`() = assertEquals(READ_MEDIA_AUDIO, permissions.audioPermission)
}
