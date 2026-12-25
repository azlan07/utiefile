package id.rak.app.ui.music

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.core.foldForSearch
import id.rak.app.data.db.SongEntity
import id.rak.app.data.music.MusicRepository
import id.rak.app.data.music.Playlist
import id.rak.app.data.music.PlaylistRepository
import id.rak.app.ui.components.RakButton
import id.rak.app.ui.components.RakSheet
import id.rak.app.ui.components.RakTextButton
import id.rak.app.ui.components.UiText
import id.rak.app.ui.components.text
import id.rak.app.ui.files.NameSheet
import id.rak.app.ui.files.SheetAction
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface PlaylistSheet {
    /** Which playlist shall [songs] go into? */
    data class Pick(val songs: List<Long>, val playlists: List<Playlist>) : PlaylistSheet
    /** [songs] are the first ones in it. */
    data class Create(val songs: List<Long> = emptyList()) : PlaylistSheet
    data class Rename(val id: Long, val name: String) : PlaylistSheet
    data class Delete(val id: Long, val name: String) : PlaylistSheet
}

@Immutable
data class PlaylistEditorState(val sheet: PlaylistSheet? = null, val nameError: UiText? = null)

/** Everything that changes a playlist, from wherever songs are shown. */
class PlaylistEditor(private val playlists: PlaylistRepository, private val music: MusicRepository, private val notify: (UiText) -> Unit) : ViewModel() {
    private val _state = MutableStateFlow(PlaylistEditorState())
    val state: StateFlow<PlaylistEditorState> = _state.asStateFlow()

    fun show(sheet: PlaylistSheet) { _state.value = PlaylistEditorState(sheet) }

    fun hide() { _state.value = PlaylistEditorState() }

    fun pickFor(songs: List<SongEntity>) {
        if (songs.isEmpty()) return notify(UiText(R.string.playlist_no_songs))
        viewModelScope.launch {
            val lists = playlists.playlists.first()
            show(if (lists.isEmpty()) PlaylistSheet.Create(songs.map { it.id }) else PlaylistSheet.Pick(songs.map { it.id }, lists))
        }
    }

    /** Songs and folders from the File tab. */
    fun pickForPaths(paths: List<String>) { viewModelScope.launch { pickFor(music.songsIn(paths)) } }

    fun add(songs: List<Long>, to: Playlist) {
        hide()
        viewModelScope.launch {
            val added = playlists.add(to.id, songs)
            notify(if (added == 0) UiText(R.string.playlist_already, to.name) else UiText(R.string.playlist_added, added, to.name))
        }
    }

    fun nameChanged() = _state.update { it.copy(nameError = null) }

    fun submitName(text: String) {
        val sheet = _state.value.sheet
        val name = text.trim()
        viewModelScope.launch {
            val own = (sheet as? PlaylistSheet.Rename)?.id
            val error = when {
                name.isEmpty() -> UiText(R.string.name_empty)
                name.length > MAX_NAME -> UiText(R.string.name_too_long)
                playlists.playlists.first().any { it.id != own && foldForSearch(it.name) == foldForSearch(name) } -> UiText(R.string.playlist_taken)
                else -> null
            }
            if (error != null) return@launch _state.update { it.copy(nameError = error) }
            hide()
            when (sheet) {
                is PlaylistSheet.Create -> {
                    playlists.create(name, sheet.songs)
                    if (sheet.songs.isNotEmpty()) notify(UiText(R.string.playlist_added, sheet.songs.size, name))
                }
                is PlaylistSheet.Rename -> playlists.rename(sheet.id, name)
                else -> {}
            }
        }
    }

    fun delete(sheet: PlaylistSheet.Delete) {
        hide()
        viewModelScope.launch {
            playlists.delete(sheet.id)
            notify(UiText(R.string.playlist_deleted, sheet.name))
        }
    }

    fun remove(id: Long, song: SongEntity) { viewModelScope.launch { playlists.remove(id, song.id) } }

    fun reorder(id: Long, songs: List<SongEntity>) { viewModelScope.launch { playlists.reorder(id, songs.map { it.id }) } }

    private companion object {
        const val MAX_NAME = 80
    }
}

@Composable
fun PlaylistSheets(state: PlaylistEditorState, editor: PlaylistEditor) {
    val name = @Composable { title: Int, start: String, confirm: Int ->
        NameSheet(stringResource(title), start, isDirectory = true, stringResource(confirm), state.nameError, { editor.nameChanged() }, editor::submitName, editor::hide)
    }
    when (val sheet = state.sheet) {
        is PlaylistSheet.Pick -> RakSheet(stringResource(R.string.playlist_add), editor::hide, subtitle = stringResource(R.string.count_songs, Formatters.count(sheet.songs.size))) {
            LazyColumn(Modifier.padding(top = 12.dp).heightIn(max = 480.dp).testTag("playlists")) {
                item(key = "new") { SheetAction(stringResource(R.string.playlist_create), R.drawable.ic_add, { editor.show(PlaylistSheet.Create(sheet.songs)) }) }
                items(sheet.playlists, key = { it.id }) { SheetAction(it.name, R.drawable.ic_queue_music, { editor.add(sheet.songs, it) }) }
            }
        }
        is PlaylistSheet.Create -> name(R.string.playlist_create, "", R.string.action_make)
        is PlaylistSheet.Rename -> name(R.string.action_rename, sheet.name, R.string.action_save)
        is PlaylistSheet.Delete -> RakSheet(stringResource(R.string.playlist_delete_title, sheet.name), editor::hide) {
            Text(stringResource(R.string.playlist_delete_body), Modifier.padding(top = 8.dp, bottom = 24.dp), style = RakType.body, color = LocalRakColors.current.inkMuted)
            RakButton(stringResource(R.string.playlist_delete), { editor.delete(sheet) }, Modifier.fillMaxWidth())
            RakTextButton(stringResource(R.string.action_cancel), editor::hide, Modifier.fillMaxWidth().padding(top = 4.dp))
        }
        null -> {}
    }
}
