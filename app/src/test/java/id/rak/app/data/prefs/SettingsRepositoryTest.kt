package id.rak.app.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import id.rak.app.playback.sound.SoundSettings
import id.rak.app.ui.theme.ThemeMode
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsRepositoryTest {
    @get:Rule val folder = TemporaryFolder()

    private suspend fun <T> withRepository(block: suspend (SettingsRepository) -> T): T {
        val job = Job()
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) {
            folder.root.resolve("settings.preferences_pb")
        }
        return block(SettingsRepository(store)).also { job.cancelAndJoin() }
    }

    @Test
    fun `starts with the system theme and onboarding pending`() = runBlocking {
        assertEquals(Settings(ThemeMode.System, pureBlack = false, onboarded = false), withRepository { it.settings.first() })
    }

    @Test
    fun `choices survive closing the app`() = runBlocking {
        withRepository {
            it.setTheme(ThemeMode.Dark)
            it.setPureBlack(true)
            it.setOnboarded()
        }
        assertEquals(Settings(ThemeMode.Dark, pureBlack = true, onboarded = true), withRepository { it.settings.first() })
    }

    @Test // AC-17-2
    fun `every switch survives closing the app`() = runBlocking {
        withRepository {
            it.setShowHidden(true); it.setUseTrash(false); it.setSkipShort(false); it.setCoverColors(false); it.setPauseOnUnplug(false)
        }
        assertEquals(Settings(showHidden = true, useTrash = false, skipShort = false, coverColors = false, pauseOnUnplug = false), withRepository { it.settings.first() })
        assertEquals("on by default", Settings(), Settings(showHidden = false, useTrash = true, skipShort = true, coverColors = true, pauseOnUnplug = true))
    }

    @Test // AC-21-4
    fun `the sound survives closing the app`() = runBlocking {
        val sound = SoundSettings(equalizer = true, gains = listOf(1, -12, 0, 3, 12), even = true)
        withRepository { it.setSound(sound) }
        assertEquals(sound, withRepository { it.settings.first() }.sound)
    }

    @Test
    fun `a damaged settings file falls back to the defaults`() = runBlocking {
        folder.root.resolve("settings.preferences_pb").writeBytes(ByteArray(64) { 0xFF.toByte() })
        assertEquals(ThemeMode.System, withRepository { it.settings.first() }.theme)
    }

    @Test
    fun `a full disk reports failure instead of crashing`() = runBlocking {
        val full = object : DataStore<Preferences> {
            override val data = flowOf(emptyPreferences())
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("No space left on device")
        }
        val repository = SettingsRepository(full)
        assertFalse(repository.setTheme(ThemeMode.Dark))
        assertFalse(repository.setPureBlack(true))
        assertFalse(repository.setOnboarded())
    }
}
