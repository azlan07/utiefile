package id.rak.app.ui.player

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.data.db.SongEntity
import id.rak.app.data.music.Cover
import id.rak.app.data.music.Lyrics
import id.rak.app.data.music.MusicRepository
import id.rak.app.data.music.PlayerColors
import id.rak.app.data.music.fileName
import id.rak.app.playback.PlaybackController
import id.rak.app.playback.QueueEntry
import id.rak.app.playback.Repeat
import id.rak.app.playback.Sleep
import id.rak.app.ui.components.Artwork
import id.rak.app.ui.music.artwork
import id.rak.app.ui.music.cover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import id.rak.app.data.cloud.drive.DRIVE_HOST
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A song in the queue with what the library knows about it. [song] is null for a file that is not in the library. */
@Immutable
data class PlayerSong(val id: String, val path: String, val title: String, val artist: String?, val album: String?, val durationMs: Long, val song: SongEntity?) {
    val cover: Cover? = song?.cover ?: if (isFile) Cover(path) else null
    val artwork: Artwork = song?.artwork ?: Artwork.of(path.substringBeforeLast('/'))
    /** False for something another app handed over, which has no place on this phone. */
    val isFile get() = "://" !in path
    val isInDrive get() = path.startsWith("https://$DRIVE_HOST/")
    val folder get() = path.substringBeforeLast('/')
}

@Immutable
data class PlayerUiState(
    val queue: List<PlayerSong>,
    val index: Int,
    val playing: Boolean,
    val durationMs: Long,
    val shuffled: Boolean,
    val repeat: Repeat,
    val colors: PlayerColors,
    /** Empty until the song has been measured. */
    val samples: FloatArray,
    /** The sleep timer is running. */
    val sleeping: Boolean = false,
    /** The equalizer or the even volume is on. */
    val tuned: Boolean = false,
) {
    val current get() = queue[index]
}

sealed interface LyricsState {
    data object Reading : LyricsState
    /** [expected] is the name of the file that would be shown. Null for songs from other apps, which have no neighbours. */
    data class Missing(val expected: String?) : LyricsState
    data class Ready(val lyrics: Lyrics) : LyricsState
}

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModel(
    private val playback: PlaybackController,
    private val music: MusicRepository,
    private val colorsOf: suspend (Cover) -> PlayerColors?,
    private val loudnessOf: suspend (path: String, modifiedAt: Long) -> FloatArray?,
    private val sleep: Flow<Sleep?> = flowOf(null),
    private val lyricsOf: (path: String) -> Lyrics? = { null },
    /** False when the player keeps utiefile's own colours. */
    private val tinted: Flow<Boolean> = flowOf(true),
    private val tuned: Flow<Boolean> = flowOf(false),
) : ViewModel() {
    private val lyricsShown = MutableStateFlow(false)

    /** Null while the cover is shown instead. */
    val lyrics: StateFlow<LyricsState?> = combine(lyricsShown, playback.state.map { it.current?.path }.distinctUntilChanged(), ::Pair).transformLatest { (shown, path) ->
        if (!shown || path == null) return@transformLatest emit(null)
        emit(LyricsState.Reading)
        if ("://" in path) return@transformLatest emit(LyricsState.Missing(null))
        val found = withContext(Dispatchers.IO) { lyricsOf(path) }
        emit(if (found == null) LyricsState.Missing("${path.fileName().substringBeforeLast('.')}.lrc") else LyricsState.Ready(found))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun toggleLyrics() = lyricsShown.update { !it }

    /** Null while the queue is empty. */
    val state: StateFlow<PlayerUiState?> = playback.state.map { it.queue.isNotEmpty() }.distinctUntilChanged()
        .flatMapLatest { if (it) playing() else flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun like(song: SongEntity) {
        viewModelScope.launch { music.setLiked(song.path, song.likedAt == null) }
    }

    private class Look(val path: String, val colors: PlayerColors, val samples: FloatArray)

    private fun playing(): Flow<PlayerUiState> {
        val library = music.songs.map { songs -> songs.associateBy { it.path } }
        val queue = combine(playback.state.map { it.queue }.distinctUntilChanged(), library) { entries, songs -> entries.map { it.with(songs[it.path]) } }.flowOn(Dispatchers.Default)
        val current = combine(queue, playback.state.map { it.current?.id }.distinctUntilChanged()) { songs, id -> songs.firstOrNull { it.id == id } }.filterNotNull()
        val look = current.map { Triple(it.path, it.cover, it.artwork) }.distinctUntilChanged().transformLatest { (path, cover, artwork) ->
            val colors = cover?.let { colorsOf(it) } ?: artwork.colors
            emit(Look(path, colors, FLAT))
            if ("://" !in path) loudnessOf(path, cover?.modifiedAt ?: 0)?.let { emit(Look(path, colors, it)) }
        }
        return combine(playback.state, queue, look, sleep.map { it != null }.distinctUntilChanged(), tinted.distinctUntilChanged()) { state, songs, look, sleeping, tinted ->
            // The queue arrives a moment after the index, and the other way round: only a pair that belongs together is shown.
            val index = songs.indexOfFirst { it.id == state.current?.id }
            if (index < 0) return@combine null
            val samples = if (look.path == songs[index].path) look.samples else FLAT
            PlayerUiState(songs, index, state.playing, state.durationMs, state.shuffled, state.repeat, if (tinted) look.colors else PlayerColors.Default, samples, sleeping)
        }.filterNotNull().combine(tuned.distinctUntilChanged()) { state, tuned -> state.copy(tuned = tuned) }
    }

    private fun QueueEntry.with(song: SongEntity?) =
        PlayerSong(id, path, song?.title ?: title, song?.artist ?: artist, song?.album ?: album, if (durationMs > 0) durationMs else song?.durationMs ?: 0, song)

    private companion object {
        val FLAT = FloatArray(0)
    }
}
