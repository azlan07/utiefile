package id.rak.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.data.prefs.Settings
import id.rak.app.data.prefs.SettingsRepository
import id.rak.app.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val repository: SettingsRepository) : ViewModel() {
    /** Null until read. */
    val state: StateFlow<Settings?> = repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _notSaved = MutableStateFlow(false)

    /** True after a choice could not be written, until the next one succeeds. */
    val notSaved: StateFlow<Boolean> = _notSaved.asStateFlow()

    fun setTheme(mode: ThemeMode) = save { repository.setTheme(mode) }

    fun setPureBlack(on: Boolean) = save { repository.setPureBlack(on) }

    private fun save(write: suspend () -> Boolean) {
        viewModelScope.launch { _notSaved.value = !write() }
    }
}
