package id.rak.app.ui.immich

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.data.cloud.immich.ImmichAlbum
import id.rak.app.data.cloud.immich.ImmichApi
import id.rak.app.data.cloud.immich.ImmichFailure
import id.rak.app.data.cloud.immich.ImmichLink
import id.rak.app.data.cloud.immich.ImmichTrouble
import id.rak.app.data.cloud.immich.Shot
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [shots] is null until the month came into view. */
@Immutable
data class Month(val key: String, val count: Int, val shots: List<Shot>? = null)

@Immutable
data class ImmichUiState(
    /** Null until the server has told. */
    val months: List<Month>? = null,
    val albums: List<ImmichAlbum>? = null,
    val refreshing: Boolean = false,
    /** Why the last look failed. What was there before stays. */
    val trouble: ImmichTrouble? = null,
    /** The place, counted over all months, of what fills the screen. */
    val viewing: Int? = null,
) {
    val count: Int get() = months.orEmpty().sumOf { it.count }

    /** Null for a place that does not exist, a month without shots while they are on their way. */
    fun at(place: Int): Pair<Month, Shot?>? {
        var left = place
        for (month in months.orEmpty()) {
            if (left < month.count) return month to month.shots?.getOrNull(left)
            left -= month.count
        }
        return null
    }

    fun placeOf(month: Int, shot: Int): Int = months.orEmpty().take(month).sumOf { it.count } + shot
}

/** The library, or one [album]. 20,000 photos are only numbers here until their month is looked at (AC-19-1). */
class ImmichViewModel(
    private val api: ImmichApi, link: StateFlow<ImmichLink>, private val album: String? = null,
    /** Whether something is on its way to the server. When that ends there is something new to see. */
    uploading: Flow<Boolean>,
) : ViewModel() {
    private val _state = MutableStateFlow(ImmichUiState())
    val state: StateFlow<ImmichUiState> = _state.asStateFlow()

    private val wanted = MutableStateFlow(emptySet<String>())
    /** Counts the looks at the server: a month that was read during an earlier one is read again when it is seen. */
    private val round = MutableStateFlow(0)
    private val readIn = mutableMapOf<String, Int>()
    private val reading = mutableSetOf<String>()
    private var looking: Job? = null

    init {
        refresh()
        viewModelScope.launch { link.drop(1).filter { it is ImmichLink.Connected && _state.value.trouble != null }.collect { refresh() } }
        viewModelScope.launch { uploading.distinctUntilChanged().drop(1).filter { !it }.collect { refresh() } }
        viewModelScope.launch {
            combine(wanted, round) { months, _ -> months }.collectLatest { months ->
                delay(PASSING_MILLIS) // months that fly by are not worth a request
                for (month in months) read(month)
            }
        }
    }

    fun refresh() {
        if (looking?.isActive == true) return
        looking = viewModelScope.launch {
            _state.update { it.copy(refreshing = true) }
            try {
                val counts = api.months(album)
                val albums = if (album == null) api.albums().sortedBy { it.albumName.lowercase() } else null
                _state.update { state ->
                    val known = state.months.orEmpty().associateBy { it.key }
                    state.copy(months = counts.map { Month(it.timeBucket, it.count, known[it.timeBucket]?.shots) }, albums = albums, trouble = null, refreshing = false)
                }
                round.value++
            } catch (error: IOException) {
                _state.update { it.copy(trouble = error.trouble, refreshing = false) }
            }
        }
    }

    /** What is on screen right now. */
    fun show(months: Set<String>) { wanted.value = months }

    fun view(place: Int?) = _state.update { it.copy(viewing = place) }

    private fun read(month: String) {
        val now = round.value
        if (readIn[month] == now || !reading.add(month)) return
        viewModelScope.launch {
            try {
                val shots = api.shots(month, album)
                readIn[month] = now
                _state.update { state -> state.copy(months = state.months?.map { if (it.key == month) it.copy(shots = shots) else it }) }
            } catch (error: IOException) {
                _state.update { it.copy(trouble = error.trouble) }
            } finally {
                reading -= month
            }
        }
    }

    private val IOException.trouble get() = (this as? ImmichFailure)?.trouble ?: ImmichTrouble.SilentAtHome

    private companion object {
        const val PASSING_MILLIS = 120L
    }
}
