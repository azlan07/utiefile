package id.rak.app.playback.sound

import id.rak.app.data.prefs.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The sound as it is right now. The player hears a change at once; it is written down when the finger rests. */
class SoundControl(private val settings: SettingsRepository, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow<SoundSettings?>(null)
    /** Null until read. */
    val state: StateFlow<SoundSettings?> = _state.asStateFlow()

    private var saving: Job? = null

    init {
        scope.launch { settings.settings.first().sound.let { _state.compareAndSet(null, it) } }
    }

    fun change(sound: SoundSettings) {
        _state.value = sound
        saving?.cancel()
        saving = scope.launch {
            delay(SETTLE_MILLIS)
            settings.setSound(sound)
        }
    }

    private companion object {
        const val SETTLE_MILLIS = 300L
    }
}
