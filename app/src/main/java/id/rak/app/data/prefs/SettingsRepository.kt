package id.rak.app.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import id.rak.app.playback.sound.SoundSettings
import id.rak.app.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

data class Settings(
    val theme: ThemeMode = ThemeMode.System,
    val pureBlack: Boolean = false,
    /** True once the first screen has been answered; later the File tab asks for access itself. */
    val onboarded: Boolean = false,
    /** Files and folders whose name starts with a dot. */
    val showHidden: Boolean = false,
    /** Voice notes and ringtones under 30 seconds stay out of the music library. */
    val skipShort: Boolean = true,
    /** Off: deleting is for good, after a question. */
    val useTrash: Boolean = true,
    /** Off: the player always has utiefile's own colours. */
    val coverColors: Boolean = true,
    /** Also when a Bluetooth speaker or headset goes away. */
    val pauseOnUnplug: Boolean = true,
    val sound: SoundSettings = SoundSettings(),
)

class SettingsRepository(private val store: DataStore<Preferences>) {

    val settings: Flow<Settings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs ->
            Settings(
                theme = ThemeMode.entries.firstOrNull { it.name == prefs[THEME] } ?: ThemeMode.System,
                pureBlack = prefs[PURE_BLACK] ?: false,
                onboarded = prefs[ONBOARDED] ?: false,
                showHidden = prefs[SHOW_HIDDEN] ?: false,
                skipShort = prefs[SKIP_SHORT] ?: true,
                useTrash = prefs[USE_TRASH] ?: true,
                coverColors = prefs[COVER_COLORS] ?: true,
                pauseOnUnplug = prefs[PAUSE_ON_UNPLUG] ?: true,
                sound = SoundSettings(prefs[EQUALIZER] ?: false, SoundSettings.read(prefs[GAINS]), prefs[EVEN] ?: false),
            )
        }

    suspend fun setTheme(mode: ThemeMode) = save { it[THEME] = mode.name }

    suspend fun setPureBlack(on: Boolean) = save { it[PURE_BLACK] = on }

    suspend fun setShowHidden(on: Boolean) = save { it[SHOW_HIDDEN] = on }

    suspend fun setSkipShort(on: Boolean) = save { it[SKIP_SHORT] = on }

    suspend fun setUseTrash(on: Boolean) = save { it[USE_TRASH] = on }

    suspend fun setCoverColors(on: Boolean) = save { it[COVER_COLORS] = on }

    suspend fun setPauseOnUnplug(on: Boolean) = save { it[PAUSE_ON_UNPLUG] = on }

    suspend fun setSound(sound: SoundSettings) = save {
        it[EQUALIZER] = sound.equalizer
        it[GAINS] = sound.gains.joinToString(",")
        it[EVEN] = sound.even
    }

    suspend fun setOnboarded() = save { it[ONBOARDED] = true }

    /** False when it could not be written. A full disk is a normal day for a file manager, so it must not crash. */
    private suspend fun save(change: (MutablePreferences) -> Unit): Boolean = try {
        store.edit { change(it) }
        true
    } catch (_: IOException) {
        false
    }

    private companion object {
        val THEME = stringPreferencesKey("theme")
        val PURE_BLACK = booleanPreferencesKey("pure_black")
        val SHOW_HIDDEN = booleanPreferencesKey("show_hidden")
        val SKIP_SHORT = booleanPreferencesKey("skip_short")
        val USE_TRASH = booleanPreferencesKey("use_trash")
        val COVER_COLORS = booleanPreferencesKey("cover_colors")
        val PAUSE_ON_UNPLUG = booleanPreferencesKey("pause_on_unplug")
        val EQUALIZER = booleanPreferencesKey("equalizer")
        val GAINS = stringPreferencesKey("equalizer_gains")
        val EVEN = booleanPreferencesKey("even_volume")
        val ONBOARDED = booleanPreferencesKey("onboarded")
    }
}
