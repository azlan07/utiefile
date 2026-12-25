package id.rak.app.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** [minutes] is null for the end of the song. */
enum class SleepAfter(val minutes: Int?) { Minutes15(15), Minutes30(30), Minutes45(45), Minutes60(60), Song(null) }

/** [endsAt] is on the clock of the timer, null for the end of the song. */
data class Sleep(val after: SleepAfter, val endsAt: Long?)

/** What the timer needs from a player. */
interface Sleeper {
    var volume: Float
    var stopAtEnd: Boolean
    /** Milliseconds until the current song is over, null when unknown. */
    val untilEnd: Long?
    fun pause()
}

/** Lets the music fade away after some time. Main thread only. */
class SleepTimer(private val scope: CoroutineScope, private val now: () -> Long) {
    private val _state = MutableStateFlow<Sleep?>(null)
    /** Null while nobody wants to sleep. */
    val state: StateFlow<Sleep?> = _state.asStateFlow()

    private var running: Job? = null

    /** Set by the service as long as it has a player. */
    var sleeper: Sleeper? = null
        set(value) {
            cancel()
            field = value
        }

    fun remainingMs(): Long? = _state.value?.endsAt?.let { (it - now()).coerceAtLeast(0) }

    fun start(after: SleepAfter) {
        cancel()
        val player = sleeper ?: return
        val endsAt = after.minutes?.let { now() + it * 60_000L }
        _state.value = Sleep(after, endsAt)
        running = scope.launch { if (endsAt == null) fadeWithSong(player) else fadeAt(endsAt, player) }
    }

    fun cancel() {
        running?.cancel()
        running = null
        if (_state.value == null) return
        _state.value = null
        sleeper?.let {
            it.stopAtEnd = false
            it.volume = 1f
        }
    }

    /** The player itself stops at the end of the song, because nobody else can do that on the spot. */
    fun onStoppedAtEnd() {
        if (_state.value?.after == SleepAfter.Song) cancel()
    }

    private suspend fun fadeAt(endsAt: Long, player: Sleeper) {
        while (true) {
            val left = endsAt - now()
            if (left <= 0) break
            delay(left)
        }
        val start = now()
        while (true) {
            val left = FADE_MILLIS - (now() - start)
            if (left <= 0) break
            player.volume = left / FADE_MILLIS.toFloat()
            delay(STEP_MILLIS)
        }
        player.pause()
        cancel()
    }

    private suspend fun fadeWithSong(player: Sleeper) {
        player.stopAtEnd = true
        while (true) {
            val left = player.untilEnd ?: Long.MAX_VALUE
            val volume = (left / FADE_MILLIS.toFloat()).coerceIn(0f, 1f)
            if (volume != player.volume) player.volume = volume
            // Looked at once a second, because the song can be changed at any time.
            delay((left - FADE_MILLIS).coerceIn(STEP_MILLIS, 1_000))
        }
    }

    private companion object {
        const val FADE_MILLIS = 5_000L
        const val STEP_MILLIS = 100L
    }
}
