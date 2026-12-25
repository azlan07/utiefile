package id.rak.app.ui.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.core.Access
import id.rak.app.core.Permissions
import id.rak.app.data.prefs.Settings
import id.rak.app.data.prefs.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AppUiState(val settings: Settings, val access: Access, val onboarded: Boolean) {
    val asksForAccess get() = !access.files && !onboarded
}

class AppViewModel(
    private val settings: SettingsRepository,
    private val permissions: Permissions,
) : ViewModel() {
    private val access = MutableStateFlow(permissions.current())

    /** Keeps the app usable for this run even when the answer cannot be written to disk. */
    private val answered = MutableStateFlow(false)

    /** Null until the settings file has been read. */
    val state: StateFlow<AppUiState?> =
        combine(settings.settings, access, answered) { saved, access, answered ->
            AppUiState(saved, access, onboarded = saved.onboarded || answered)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Called on every resume: access can change on a system screen while the app is in the background. */
    fun refreshAccess() {
        access.value = permissions.current()
        if (access.value.files) finishOnboarding()
    }

    fun finishOnboarding() {
        answered.value = true
        viewModelScope.launch { settings.setOnboarded() }
    }
}
