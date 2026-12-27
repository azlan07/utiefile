package id.rak.app.ui.share

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.data.files.FileEntry
import id.rak.app.data.share.LocalAddresses
import id.rak.app.data.share.ShareItem
import id.rak.app.data.share.ShareServer
import id.rak.app.data.share.ShareTraffic
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [urls] is null while looking, and empty without Wi-Fi or hotspot. */
@Immutable
data class ShareUiState(val files: List<FileEntry> = emptyList(), val urls: List<String>? = null, val traffic: ShareTraffic = ShareTraffic(), val failed: Boolean = false)

/** Keeps the server alive for as long as the screen is in sight. A turned phone keeps it too, because this outlives the turn. */
class ShareViewModel(files: List<FileEntry>, private val addresses: LocalAddresses, private val page: (List<ShareItem>) -> String, private val io: CoroutineDispatcher = Dispatchers.IO) : ViewModel() {
    private val items = ShareItem.of(files)
    private val code = ShareServer.newCode()
    private val _state = MutableStateFlow(ShareUiState(files))
    val state: StateFlow<ShareUiState> = _state.asStateFlow()

    private var server: ShareServer? = null
    private var watching: Job? = null

    fun start() {
        if (server != null) return
        val server = try {
            ShareServer(items, page, addresses::find, code)
        } catch (_: IOException) {
            _state.update { it.copy(failed = true) }
            return
        }
        this.server = server
        val before = _state.value.traffic
        watching = viewModelScope.launch {
            launch {
                while (true) { // sixteen thousand times a second would be too often to draw
                    server.traffic.value.let { now -> _state.update { it.copy(traffic = ShareTraffic(now.active, before.finished + now.finished, before.bytes + now.bytes)) } }
                    delay(LOOK_MILLIS)
                }
            }
            while (true) {
                val urls = withContext(io) { addresses.find().map(server::urlAt) }
                _state.update { it.copy(urls = urls, failed = false) }
                delay(SEARCH_MILLIS)
            }
        }
    }

    /** Nobody can download anything from here on. */
    fun stop() {
        watching?.cancel()
        server?.close()
        server = null
        _state.update { it.copy(urls = null, traffic = it.traffic.copy(active = 0)) }
    }

    override fun onCleared() = stop()

    private companion object {
        const val LOOK_MILLIS = 300L
        const val SEARCH_MILLIS = 2_000L
    }
}
