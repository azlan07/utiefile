package id.rak.app.data.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CloudSettingsTest {
    @get:Rule val folder = TemporaryFolder()

    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private var phone = newKey()
    private val file by lazy { folder.root.resolve("cloud.preferences_pb") }
    private val settings by lazy { CloudSettings(PreferenceDataStoreFactory.create { file }, SecretStore { phone }) }

    @Test // AC-20-5, SECURITY §5
    fun `the key is not readable in the file and not part of the settings`() = runBlocking {
        assertTrue(settings.setImmichKey("rahasia-sekali-3f9a"))
        assertEquals("rahasia-sekali-3f9a", settings.immichKey())
        assertTrue(settings.immich.first().hasKey)
        assertFalse("rahasia" in settings.immich.first().toString())
        assertFalse("rahasia" in file.readBytes().decodeToString())
    }

    @Test
    fun `a key from another phone is no key`() = runBlocking {
        settings.setImmichKey("rahasia")
        phone = newKey()
        assertNull(settings.immichKey())
    }

    @Test
    fun `the same key never looks the same twice`() {
        val secrets = SecretStore { phone }
        assertNotEquals(secrets.lock("a"), secrets.lock("a"))
        assertNull(secrets.unlock("bukan sandi"))
        assertNull(secrets.unlock(""))
    }

    @Test
    fun `disconnecting forgets everything about Immich and nothing about Drive`() = runBlocking {
        settings.setDriveAccount("a@b.c")
        settings.setAddresses("http://nas:2283/", null)
        settings.setImmichKey("rahasia")
        settings.setAlbum("1", "Keluarga")
        settings.setWifiOnly(false)
        assertTrue(settings.immich.first().isComplete)
        settings.forgetImmich()
        assertEquals(ImmichSettings(), settings.immich.first())
        assertNull(settings.immichKey())
        assertEquals("a@b.c", settings.driveAccount.first())
    }
}
