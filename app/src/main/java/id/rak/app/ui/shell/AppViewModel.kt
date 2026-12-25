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

data class AppUiState(val settings: Settings, val access: Access) {
    val asksForAccess get() = !access.files && !settings.onboarded
}

class AppViewModel(
    private val settings: SettingsRepository,
    private val permissions: Permissions,
) : ViewModel() {
    private val access = MutableStateFlow(permissions.current())

    /** Null until the settings file has been read. */
    val state: StateFlow<AppUiState?> =
        combine(settings.settings, access, ::AppUiState).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Called on every resume: access can change on a system screen while the app is in the background. */
    fun refreshAccess() {
        access.value = permissions.current()
        if (access.value.files) finishOnboarding()
    }

    fun finishOnboarding() {
        viewModelScope.launch { settings.setOnboarded() }
    }
}
