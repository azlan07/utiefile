package id.rak.app.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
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
)

class SettingsRepository(private val store: DataStore<Preferences>) {

    val settings: Flow<Settings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs ->
            Settings(
                theme = ThemeMode.entries.firstOrNull { it.name == prefs[THEME] } ?: ThemeMode.System,
                pureBlack = prefs[PURE_BLACK] ?: false,
                onboarded = prefs[ONBOARDED] ?: false,
            )
        }

    suspend fun setTheme(mode: ThemeMode) { store.edit { it[THEME] = mode.name } }

    suspend fun setPureBlack(on: Boolean) { store.edit { it[PURE_BLACK] = on } }

    suspend fun setOnboarded() { store.edit { it[ONBOARDED] = true } }

    private companion object {
        val THEME = stringPreferencesKey("theme")
        val PURE_BLACK = booleanPreferencesKey("pure_black")
        val ONBOARDED = booleanPreferencesKey("onboarded")
    }
}
