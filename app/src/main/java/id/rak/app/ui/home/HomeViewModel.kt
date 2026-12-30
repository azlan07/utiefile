package id.rak.app.ui.home

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.core.FileKind
import id.rak.app.data.db.SongEntity
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.RecentFiles
import id.rak.app.data.files.TrashRepository
import id.rak.app.data.storage.Cleaner
import id.rak.app.data.storage.JunkReport
import id.rak.app.data.storage.Space
import id.rak.app.data.storage.StorageRepository
import id.rak.app.data.storage.UsageRepository
import id.rak.app.data.storage.Volume
import id.rak.app.data.storage.Volumes
import id.rak.app.data.storage.usageOf
import id.rak.app.playback.sound.SoundSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class Card(val volume: Volume, val space: Space)

/** [space] is null when Android does not tell, [shelf] and [freeable] until the files were counted. */
@Immutable
data class HomeUiState(
    val space: Space?,
    val cards: List<Card> = emptyList(),
    val trashBytes: Long = 0,
    val shelf: Map<FileKind, Long>? = null,
    val freeable: Long? = null,
    val recents: List<FileEntry> = emptyList(),
    /** What came to the phone last. Null until somebody has looked. */
    val newest: List<FileEntry>? = null,
    /** Everywhere a file can lie, to call the top folders by their names. */
    val volumes: List<Volume> = emptyList(),
    /** Connected by the owner, whether or not they answer right now. */
    val drive: Boolean = false,
    val immich: Boolean = false,
    val sound: SoundSettings? = null,
    /** Null without any songs. */
    val music: MusicSummary? = null,
)

private class Known(val readable: Map<FileKind, Long>?, val junk: JunkReport?, val recents: List<FileEntry>, val newest: List<FileEntry>?)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val storage: StorageRepository, private val volumes: Volumes, trash: TrashRepository, usage: UsageRepository, private val recents: RecentFiles, cleaner: Cleaner,
    /** Google Drive and Immich, in this order. */
    services: Flow<Pair<Boolean, Boolean>> = flowOf(false to false),
    sound: Flow<SoundSettings?> = flowOf(null), songs: Flow<List<SongEntity>> = flowOf(emptyList()),
    /** Where the song in the player is, also while it is paused. */
    current: Flow<String?> = flowOf(null),
    newest: Flow<List<FileEntry>?> = flowOf(emptyList()),
) : ViewModel() {
    private val measured = MutableStateFlow<HomeUiState?>(null)
    private val mayRead = MutableStateFlow(false)

    /** Nothing of this can be known, or should be tried, before the files may be read. */
    private val known = mayRead.flatMapLatest { allowed ->
        if (allowed) combine(usage.readable, cleaner.report, recents.files, newest, ::Known) else flowOf(Known(null, null, emptyList(), null))
    }

    private val heard = combine(sound, songs, current) { sound, songs, current ->
        // The card and the little player in the dock must not name two different songs.
        val last = songs.firstOrNull { it.path == current } ?: songs.filter { it.lastPlayedAt != null }.maxByOrNull { it.lastPlayedAt!! }
        sound to songs.firstOrNull()?.let { first -> MusicSummary(songs.size, last, first) }
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    /** Null until the first numbers are in. */
    val state: StateFlow<HomeUiState?> = combine(measured, trash.entries, known, services, heard) { home, deleted, known, (drive, immich), (sound, music) ->
        val trashBytes = deleted.sumOf { it.sizeBytes }
        home?.copy(
            trashBytes = trashBytes, drive = drive, immich = immich, sound = sound, music = music, recents = known.recents, newest = known.newest, freeable = known.junk?.let { it.freeable + trashBytes },
            shelf = known.readable?.let { readable -> home.space?.let { usageOf(it.used, readable) } },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refresh(filesAllowed: Boolean) {
        mayRead.value = filesAllowed
        recents.lookAgain()
        viewModelScope.launch {
            val all = volumes.all()
            measured.value = HomeUiState(storage.internal(), all.filter { it.removable }.map { Card(it, storage.of(it)) }, volumes = all)
        }
    }
}
