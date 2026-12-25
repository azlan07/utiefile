package id.rak.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.data.storage.Space
import id.rak.app.data.storage.StorageRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data object Unreadable : HomeUiState
    data class Ready(val space: Space) : HomeUiState
}

class HomeViewModel(private val storage: StorageRepository) : ViewModel() {
    private val _state = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            _state.value = storage.internal()?.let(HomeUiState::Ready) ?: HomeUiState.Unreadable
        }
    }
}
