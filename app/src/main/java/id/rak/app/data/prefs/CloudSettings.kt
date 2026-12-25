package id.rak.app.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Addresses were checked by UrlPolicy before they got here. */
data class ImmichSettings(
    val tailscale: String? = null,
    val home: String? = null,
    val hasKey: Boolean = false,
    val connectTailscale: Boolean = true,
    /** Uploads wait for Wi-Fi. */
    val wifiOnly: Boolean = true,
    /** Where uploads go besides the timeline. Null for no album. */
    val albumId: String? = null,
    val albumName: String? = null,
) {
    val isComplete get() = hasKey && (tailscale != null || home != null)
}

/** What the owner has connected. The key itself is only ever handed out on request, never as part of a state. */
class CloudSettings(private val store: DataStore<Preferences>, private val secrets: SecretStore) {
    private val data = store.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    val immich: Flow<ImmichSettings> = data.map { prefs ->
        ImmichSettings(
            tailscale = prefs[TAILSCALE], home = prefs[HOME], hasKey = prefs[KEY] != null,
            connectTailscale = prefs[CONNECT_TAILSCALE] ?: true, wifiOnly = prefs[WIFI_ONLY] ?: true,
            albumId = prefs[ALBUM_ID], albumName = prefs[ALBUM_NAME],
        )
    }.distinctUntilChanged()

    /** The address of the Google account, or null when Drive is not connected. */
    val driveAccount: Flow<String?> = data.map { it[DRIVE_ACCOUNT] }.distinctUntilChanged()

    @Volatile private var unlocked: Pair<String, String?>? = null

    /** Every picture asks for it, and the key store is slow. */
    suspend fun immichKey(): String? {
        val locked = data.first()[KEY] ?: return null
        unlocked?.let { (from, key) -> if (from == locked) return key }
        return secrets.unlock(locked).also { unlocked = locked to it }
    }

    /** The last letters of the key, to tell one from another. Empty when it is so short that they would give half of it away. */
    val immichKeyEnd: Flow<String?> = data.map { it[KEY] }.distinctUntilChanged().map { locked -> if (locked == null) null else immichKey()?.let { if (it.length >= 16) it.takeLast(4) else "" } }

    suspend fun setAddresses(tailscale: String?, home: String?) = save { it.put(TAILSCALE, tailscale); it.put(HOME, home) }

    suspend fun setImmichKey(key: String): Boolean {
        val locked = secrets.lock(key) ?: return false
        return save { it[KEY] = locked }
    }

    suspend fun setConnectTailscale(on: Boolean) = save { it[CONNECT_TAILSCALE] = on }

    suspend fun setWifiOnly(on: Boolean) = save { it[WIFI_ONLY] = on }

    suspend fun setAlbum(id: String?, name: String?) = save { it.put(ALBUM_ID, id); it.put(ALBUM_NAME, name) }

    suspend fun forgetImmich() = save { prefs -> listOf(TAILSCALE, HOME, KEY, ALBUM_ID, ALBUM_NAME).forEach { prefs -= it }; prefs -= CONNECT_TAILSCALE; prefs -= WIFI_ONLY }

    suspend fun setDriveAccount(email: String?) = save { it.put(DRIVE_ACCOUNT, email) }

    private fun MutablePreferences.put(key: Preferences.Key<String>, value: String?) { if (value == null) this -= key else this[key] = value }

    private suspend fun save(change: (MutablePreferences) -> Unit): Boolean = try {
        store.edit { change(it) }
        true
    } catch (_: IOException) {
        false
    }

    private companion object {
        val TAILSCALE = stringPreferencesKey("immich_tailscale")
        val HOME = stringPreferencesKey("immich_home")
        val KEY = stringPreferencesKey("immich_key")
        val CONNECT_TAILSCALE = booleanPreferencesKey("immich_connect_tailscale")
        val WIFI_ONLY = booleanPreferencesKey("immich_wifi_only")
        val ALBUM_ID = stringPreferencesKey("immich_album")
        val ALBUM_NAME = stringPreferencesKey("immich_album_name")
        val DRIVE_ACCOUNT = stringPreferencesKey("drive_account")
    }
}
