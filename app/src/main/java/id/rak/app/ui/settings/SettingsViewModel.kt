package id.rak.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.data.prefs.Settings
import id.rak.app.data.prefs.SettingsRepository
import id.rak.app.ui.theme.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val repository: SettingsRepository) : ViewModel() {
    /** Null until read. */
    val state: StateFlow<Settings?> = repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setTheme(mode: ThemeMode) { viewModelScope.launch { repository.setTheme(mode) } }

    fun setPureBlack(on: Boolean) { viewModelScope.launch { repository.setPureBlack(on) } }
}
