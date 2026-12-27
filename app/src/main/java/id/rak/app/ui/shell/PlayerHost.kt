package id.rak.app.ui.shell

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.rak.app.AppContainer
import id.rak.app.MainActivity
import id.rak.app.R
import id.rak.app.core.Access
import id.rak.app.data.db.SongEntity
import id.rak.app.data.music.lyricsBeside
import id.rak.app.playback.externalAudio
import id.rak.app.ui.components.CoverArt
import id.rak.app.ui.components.DockPlayer
import id.rak.app.ui.components.DockTab
import id.rak.app.ui.components.UiText
import id.rak.app.ui.files.FileActionsViewModel
import id.rak.app.ui.player.PlayerActions
import id.rak.app.ui.player.PlayerOverlay
import id.rak.app.ui.player.PlayerPosition
import id.rak.app.ui.player.PlayerSheet
import id.rak.app.ui.player.PlayerSong
import id.rak.app.ui.player.PlayerUiState
import id.rak.app.ui.player.PlayerViewModel
import id.rak.app.ui.player.QueueSheet
import id.rak.app.ui.player.SleepSheet
import id.rak.app.ui.sound.SoundSheet
import id.rak.app.ui.player.SongActions
import id.rak.app.ui.player.SongSheet
import id.rak.app.ui.player.pullsUp
import id.rak.app.ui.player.rememberPlayerPosition
import id.rak.app.ui.player.rememberPlayerSheet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The player as every screen sees it: something that can be told to play, with a dock, a full screen and its sheets. */
@Stable
class PlayerHost internal constructor(
    private val container: AppContainer,
    private val scope: CoroutineScope,
    private val viewModel: PlayerViewModel,
    val sheet: PlayerSheet,
    private val position: PlayerPosition,
    private val now: State<PlayerUiState?>,
    private val askToNotify: () -> Unit,
    private val notify: (UiText) -> Unit,
    private val openFile: (path: String) -> Unit,
    private val addToPlaylist: (List<SongEntity>) -> Unit,
) {
    private data class SongMenu(val song: SongEntity, val remove: ((SongEntity) -> Unit)?)

    private var queueOpen by mutableStateOf(false)
    private var sleepOpen by mutableStateOf(false)
    private var soundOpen by mutableStateOf(false)
    private var menu by mutableStateOf<SongMenu?>(null)

    val currentPath: String? get() = now.value?.current?.path
    val isPlaying: Boolean get() = now.value?.playing == true

    /** Goes on where [song] was left, or starts it among [library]. While something plays it stops that. */
    fun resume(song: SongEntity, library: List<String>) {
        if (isPlaying || currentPath == song.path) toggle() else play(library, library.indexOf(song.path).coerceAtLeast(0))
    }

    fun play(paths: List<String>, start: Int = 0, shuffled: Boolean = false, open: Boolean = false) {
        askToNotify()
        scope.launch {
            container.playback.play(paths, start, shuffled).join()
            if (open) sheet.open()
        }
    }

    /** Straight from Drive, song after song. */
    fun playStreams(addresses: List<String>, titles: List<String>, start: Int, shuffled: Boolean = false) {
        askToNotify()
        scope.launch {
            container.playback.play(addresses, start, shuffled, titles).join()
            sheet.open()
        }
    }

    fun playExternal(address: String, title: String?) {
        askToNotify()
        scope.launch {
            container.playback.playExternal(address, title).join()
            sheet.open()
        }
    }

    /** [remove] takes the song out of the playlist it is shown in. */
    fun showMenu(song: SongEntity, remove: ((SongEntity) -> Unit)? = null) { menu = SongMenu(song, remove) }

    private fun toggle() {
        if (now.value?.playing == false) askToNotify()
        container.playback.toggle()
    }

    private fun show(path: String) {
        queueOpen = false
        sheet.close()
        openFile(path)
    }

    private val actions = PlayerActions(
        toggle = ::toggle, next = { container.playback.next() }, previous = { container.playback.previous() }, previousSong = { container.playback.previousSong() },
        seekTo = { container.playback.seekTo(it) }, seekToTime = { container.playback.seekToTime(it) }, toggleShuffle = { container.playback.toggleShuffle() }, cycleRepeat = { container.playback.cycleRepeat() },
        like = viewModel::like, openFolder = { show(it.path) }, openQueue = { queueOpen = true }, toggleLyrics = viewModel::toggleLyrics, openSleep = { sleepOpen = true }, openSound = { soundOpen = true }, openMenu = { it.song?.let { song -> showMenu(song) } ?: show(it.path) },
    )

    @Composable
    fun Dock(tab: DockTab, onTab: (DockTab) -> Unit, instead: (@Composable () -> Unit)?) {
        val state = now.value
        id.rak.app.ui.components.Dock(
            tab, onTab,
            player = state?.let { DockPlayer(it.current.title, it.samples, { position.shown }, it.playing) },
            Modifier.onPlaced { sheet.dockTop = it.positionInRoot().y },
            onOpenPlayer = sheet::open, onTogglePlay = ::toggle, onNext = actions.next,
            cover = { state?.current?.let { MiniCover(it) } },
            playerModifier = Modifier.pullsUp(sheet),
            instead = instead,
        )
    }

    @Composable
    private fun MiniCover(song: PlayerSong) = CoverArt(song.cover, song.artwork, Modifier.onPlaced { sheet.miniCover = it.positionInRoot() })

    @Composable
    fun Overlay() {
        val state = now.value
        val lyrics by viewModel.lyrics.collectAsStateWithLifecycle()
        if (state != null) PlayerOverlay(state, sheet, position, actions, lyrics)
        if (soundOpen) {
            val sound by container.sound.state.collectAsStateWithLifecycle()
            sound?.let { SoundSheet(it, container.sound::change, onDismiss = { soundOpen = false }) }
        }
        if (sleepOpen) {
            val sleep by container.sleepTimer.state.collectAsStateWithLifecycle()
            SleepSheet(
                sleep?.after, container.sleepTimer::remainingMs,
                onPick = { after ->
                    sleepOpen = false
                    container.sleepTimer.start(after)
                    notify(after.minutes?.let { UiText(R.string.sleep_set, it) } ?: UiText(R.string.sleep_set_song))
                },
                onOff = { sleepOpen = false; container.sleepTimer.cancel() }, onDismiss = { sleepOpen = false },
            )
        }
        if (state != null && queueOpen) {
            QueueSheet(
                state, onPlay = { container.playback.playAt(it) }, onMove = { from, to -> container.playback.move(from, to) }, onRemove = { container.playback.remove(it) },
                onDismiss = { queueOpen = false },
            )
        }
        menu?.let { (song, remove) ->
            SongSheet(
                song, queueable = song.path != currentPath,
                SongActions(
                    like = { viewModel.like(it) },
                    add = { added, next ->
                        container.playback.add(listOf(added.path), next)
                        notify(UiText(if (next) R.string.queue_added_next else R.string.queue_added))
                    },
                    addToPlaylist = { addToPlaylist(listOf(it)) }, removeFromPlaylist = remove, showInFolder = ::show,
                ),
                onDismiss = { menu = null },
            )
        }
    }
}

@Composable
internal fun rememberPlayerHost(container: AppContainer, access: Access, messages: FileActionsViewModel, addToPlaylist: (List<SongEntity>) -> Unit, openFile: (path: String) -> Unit): PlayerHost {
    val scope = rememberCoroutineScope()
    val playback = container.playback
    val viewModel = viewModel { PlayerViewModel(playback, container.music, container.coverColors::of, container.waveforms::of, container.sleepTimer.state, ::lyricsBeside, container.settings.settings.map { it.coverColors }, container.sound.state.map { it?.equalizer == true || it?.even == true }) }
    val sheet = rememberPlayerSheet()
    val position = rememberPlayerPosition(playback::progress)
    val now = viewModel.state.collectAsStateWithLifecycle()
    val ask by rememberUpdatedState(rememberNotificationRequest())
    val open by rememberUpdatedState(openFile)
    LifecycleStartEffect(playback) {
        playback.start()
        onStopOrDispose { playback.stop() }
    }
    LaunchedEffect(access.audio) { if (access.audio) container.music.keepInSync() }
    LaunchedEffect(playback) { playback.failures.collect { messages.notify(UiText(R.string.player_failed, it)) } }
    // Nothing left to show: the last song was taken out of the queue.
    LaunchedEffect(now.value == null) { if (now.value == null && playback.state.value.queue.isEmpty()) sheet.close() }
    return remember(viewModel, sheet) { PlayerHost(container, scope, viewModel, sheet, position, now, { ask() }, messages::notify, { open(it) }, addToPlaylist) }
}

/** Opened from the playback notification, or by another app to play a file. */
@Composable
internal fun HandleRequests(requests: MutableStateFlow<Intent?>, player: PlayerHost) {
    val context = LocalContext.current
    val request by requests.collectAsState()
    LaunchedEffect(request) {
        val intent = request ?: return@LaunchedEffect
        when (intent.action) {
            MainActivity.ACTION_OPEN_PLAYER -> player.sheet.open()
            Intent.ACTION_VIEW -> intent.data?.let { externalAudio(context, it) }?.let { player.playExternal(it.address, it.title) }
        }
        requests.value = null
    }
}
