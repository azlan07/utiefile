package id.rak.app.data.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import id.rak.app.ui.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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

    @Test
    fun `a damaged settings file falls back to the defaults`() = runBlocking {
        folder.root.resolve("settings.preferences_pb").writeBytes(ByteArray(64) { 0xFF.toByte() })
        assertEquals(ThemeMode.System, withRepository { it.settings.first() }.theme)
    }
}
