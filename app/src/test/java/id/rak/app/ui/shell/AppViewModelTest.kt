package id.rak.app.ui.shell

import android.os.Looper
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import id.rak.app.TestAccess
import id.rak.app.core.Permissions
import id.rak.app.data.prefs.SettingsRepository
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class AppViewModelTest {
    private val fullDisk = object : DataStore<Preferences> {
        override val data = flowOf(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            throw IOException("No space left on device")
    }

    @Before
    fun setUp() = TestAccess.freshInstall()

    @Test
    fun `music only still gets in when the choice cannot be saved`() {
        val app = AppViewModel(SettingsRepository(fullDisk), Permissions(RuntimeEnvironment.getApplication()))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(true, app.state.value?.asksForAccess)
        TestAccess.setAudio(true)
        app.refreshAccess()
        app.finishOnboarding()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(false, app.state.value?.asksForAccess)
    }
}
