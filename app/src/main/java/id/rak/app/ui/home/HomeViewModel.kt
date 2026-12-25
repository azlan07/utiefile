package id.rak.app.ui.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.data.files.TrashRepository
import id.rak.app.data.storage.Space
import id.rak.app.data.storage.StorageRepository
import id.rak.app.data.storage.Volume
import id.rak.app.data.storage.Volumes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class Card(val volume: Volume, val space: Space)

/** [space] is null when Android does not tell. */
@Immutable
data class HomeUiState(val space: Space?, val cards: List<Card> = emptyList(), val trashBytes: Long = 0)

class HomeViewModel(private val storage: StorageRepository, private val volumes: Volumes, trash: TrashRepository) : ViewModel() {
    private val measured = MutableStateFlow<HomeUiState?>(null)

    /** Null until the first numbers are in. */
    val state: StateFlow<HomeUiState?> = combine(measured, trash.entries) { home, entries ->
        home?.copy(trashBytes = entries.sumOf { it.sizeBytes })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refresh() {
        viewModelScope.launch {
            measured.value = HomeUiState(storage.internal(), volumes.all().filter { it.removable }.map { Card(it, storage.of(it)) })
        }
    }
}
