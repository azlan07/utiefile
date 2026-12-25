package id.rak.app.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.R
import id.rak.app.data.cloud.NetworkState
import id.rak.app.data.cloud.ServerAddress
import id.rak.app.data.cloud.UrlPolicy
import id.rak.app.data.cloud.immich.ImmichAlbum
import id.rak.app.data.cloud.immich.ImmichApi
import id.rak.app.data.cloud.immich.ImmichConnector
import id.rak.app.data.cloud.immich.ImmichLink
import id.rak.app.data.cloud.immich.Tailscale
import id.rak.app.data.prefs.CloudSettings
import id.rak.app.data.prefs.ImmichSettings
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the server has to choose from for uploads. */
@Immutable
sealed interface AlbumChoice {
    data object Loading : AlbumChoice
    data object Failed : AlbumChoice
    data class Ready(val albums: List<ImmichAlbum>) : AlbumChoice
}

@Immutable
data class ImmichSettingsState(
    val saved: ImmichSettings = ImmichSettings(),
    val link: ImmichLink = ImmichLink.Unset,
    /** The last letters of the key, to tell one from another. The rest never gets here. */
    val keyEnd: String? = null,
    val tailscaleInstalled: Boolean = false,
    val vpn: Boolean = false,
    /** What is wrong with what was typed, as texts. */
    val tailscaleError: Int? = null,
    val homeError: Int? = null,
    val keyError: Int? = null,
    /** Not null while an album is chosen. */
    val albums: AlbumChoice? = null,
    /** Counts what was saved, so that the page can let go of what was typed. */
    val savedTimes: Int = 0,
)

/** The page "Sambungan Immich", PRD FR-20. */
class ImmichSettingsViewModel(
    private val settings: CloudSettings, private val connector: ImmichConnector, private val api: ImmichApi, private val tailscale: Tailscale, networks: StateFlow<NetworkState>,
    private val forget: suspend () -> Unit,
) : ViewModel() {
    private val own = MutableStateFlow(ImmichSettingsState(tailscaleInstalled = tailscale.isInstalled))

    /** Null until the settings are read. */
    val state: StateFlow<ImmichSettingsState?> = combine(own, settings.immich, settings.immichKeyEnd, connector.link, networks) { own, saved, end, link, network ->
        own.copy(saved = saved, keyEnd = end, link = link, vpn = network.vpn)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The owner may come back from the app store, or from Tailscale. */
    fun lookAgain() = own.update { it.copy(tailscaleInstalled = tailscale.isInstalled) }

    /** For as long as the page is visible. */
    suspend fun stayConnected() = connector.stayConnected()

    /** Nothing is kept unless everything is fine. An empty [key] leaves the one that is there. */
    fun save(tailscale: String, home: String, key: String) {
        val far = read(tailscale)
        val near = read(home)
        val hasKey = state.value?.saved?.hasKey == true
        val errors = own.value.copy(
            tailscaleError = far.error ?: R.string.address_needed.takeIf { tailscale.isBlank() && home.isBlank() }, homeError = near.error,
            keyError = R.string.key_needed.takeIf { key.isBlank() && !hasKey },
        )
        own.value = errors
        if (errors.tailscaleError != null || errors.homeError != null || errors.keyError != null) return
        viewModelScope.launch {
            val kept = settings.setAddresses(far.url, near.url) && (key.isBlank() || settings.setImmichKey(key.trim()))
            own.update { if (kept) it.copy(savedTimes = it.savedTimes + 1) else it.copy(keyError = R.string.key_not_kept) }
            if (kept) connector.connect(again = true)
        }
    }

    fun typed() = own.update { it.copy(tailscaleError = null, homeError = null, keyError = null) }

    fun test(wake: Boolean = false) { viewModelScope.launch { connector.connect(again = true, wake = wake) } }

    fun setConnectTailscale(on: Boolean) { viewModelScope.launch { settings.setConnectTailscale(on) } }

    fun setWifiOnly(on: Boolean) { viewModelScope.launch { settings.setWifiOnly(on) } }

    fun chooseAlbum() {
        own.update { it.copy(albums = AlbumChoice.Loading) }
        viewModelScope.launch {
            val choice = try { AlbumChoice.Ready(api.albums().sortedBy { it.albumName.lowercase() }) } catch (_: IOException) { AlbumChoice.Failed }
            own.update { if (it.albums == null) it else it.copy(albums = choice) }
        }
    }

    fun closeAlbums() = own.update { it.copy(albums = null) }

    /** Null for no album. */
    fun setAlbum(album: ImmichAlbum?) {
        closeAlbums()
        viewModelScope.launch { settings.setAlbum(album?.id, album?.albumName) }
    }

    fun disconnect() { viewModelScope.launch { forget(); own.update { it.copy(savedTimes = it.savedTimes + 1) } } }

    private class Typed(val url: String?, val error: Int?)

    private fun read(text: String): Typed = if (text.isBlank()) Typed(null, null) else when (val address = UrlPolicy.read(text)) {
        is ServerAddress.Good -> Typed(address.url.toString().removeSuffix("/"), null)
        ServerAddress.Unreadable -> Typed(null, R.string.address_unreadable)
        ServerAddress.NeedsHttps -> Typed(null, R.string.address_needs_https)
    }
}
