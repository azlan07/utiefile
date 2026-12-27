package id.rak.app.ui.music

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.data.db.SongEntity
import id.rak.app.data.music.MusicRepository
import id.rak.app.data.music.PlaylistRepository
import id.rak.app.data.prefs.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

enum class MusicTab { Songs, Albums, Artists, Folders, Playlists }

@Immutable
data class MusicUiState(
    val songs: List<SongEntity> = emptyList(),
    val albums: List<SongGroup> = emptyList(),
    val artists: List<SongGroup> = emptyList(),
    val folders: List<SongGroup> = emptyList(),
    val shelf: List<SongGroup> = emptyList(),
    val sort: SongSort = SongSort.Title,
    /** "Disukai" and "Paling sering diputar" first, then the owner's own. */
    val playlists: List<SongList> = emptyList(),
)

/** Every song the owner wants to see. */
fun libraryOf(music: MusicRepository, settings: SettingsRepository): Flow<List<SongEntity>> =
    combine(music.songs, settings.settings.map { it.skipShort }.distinctUntilChanged()) { songs, skip -> songs.withoutShort(skip) }

/** One library for the music tab and for every album, artist and folder opened from it. */
class MusicViewModel(music: MusicRepository, playlists: PlaylistRepository, settings: SettingsRepository) : ViewModel() {
    private val sort = MutableStateFlow(SongSort.Title)
    private val tab = MutableStateFlow(MusicTab.Songs)
    val currentTab: StateFlow<MusicTab> = tab

    private val library = libraryOf(music, settings)

    /** Null while the library is being read. */
    val state: StateFlow<MusicUiState?> = combine(library, sort, combine(playlists.playlists, music.songs, ::songListsOf)) { songs, sort, lists ->
        val albums = albumsOf(songs)
        MusicUiState(songs.sortedFor(sort), albums, artistsOf(songs), foldersOf(songs), shelfOf(albums), sort, lists)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun open(target: MusicTab) { tab.value = target }

    fun sortBy(target: SongSort) { sort.value = target }
}

/** Null when it is gone, for example after its last song was deleted. */
internal fun MusicUiState.group(tab: MusicTab, key: String): SongGroup? = when (tab) {
    MusicTab.Albums -> albums
    MusicTab.Artists -> artists
    MusicTab.Folders -> folders
    else -> emptyList()
}.firstOrNull { it.key == key }
