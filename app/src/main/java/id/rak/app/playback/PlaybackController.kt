package id.rak.app.playback

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import id.rak.app.data.music.MusicRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.ExecutionException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** One song in the queue. [id] stays the same when the song moves in the queue or on the disk. */
@Immutable
data class QueueEntry(val id: String, val path: String, val title: String, val artist: String?, val album: String?, val durationMs: Long)

enum class Repeat { Off, All, One }

@Immutable
data class PlaybackState(
    val queue: List<QueueEntry> = emptyList(),
    val index: Int = 0,
    /** What the button shows: also true while the player is still loading. */
    val playing: Boolean = false,
    val durationMs: Long = 0,
    val shuffled: Boolean = false,
    val repeat: Repeat = Repeat.Off,
) {
    val current: QueueEntry? get() = queue.getOrNull(index)
}

/** The screens' side of the player. Connected while the app is visible. Main thread only. */
@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackController(
    private val music: MusicRepository,
    private val files: QueueFiles,
    private val scope: CoroutineScope,
    private val connect: suspend () -> MediaController,
) {
    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    /** Titles of songs that could not be played. */
    val failures: SharedFlow<String> = files.unplayable

    private var controller = CompletableDeferred<MediaController>()
    private var connected: MediaController? = null
    private var connecting: Job? = null

    init {
        scope.launch { files.changes.collect { refreshQueue() } }
    }

    fun start() {
        if (connecting != null) return
        connecting = scope.launch {
            val player = try {
                connect()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                connecting = null // the next start tries again
                return@launch
            }
            player.addListener(listener)
            connected = player
            controller.complete(player)
            refreshQueue()
        }
    }

    /** What was on screen stays in [state] until the next [start]. */
    fun stop() {
        connecting?.cancel()
        connecting = null
        connected?.release()
        connected = null
        controller.cancel()
        controller = CompletableDeferred()
    }

    /** [paths] become the queue. With [shuffled] the song at [start] is ignored and a random one begins. [titles] are for addresses that say nothing themselves. */
    fun play(paths: List<String>, start: Int = 0, shuffled: Boolean = false, titles: List<String>? = null) = command { player ->
        if (paths.isEmpty()) return@command
        val songs = music.findAll(paths)
        val items = paths.mapIndexed { position, path -> queueItem(files, path, songs[path], position, titles?.get(position)) }
        val order = if (shuffled) items.shuffled() else items
        player.setMediaItems(order, if (shuffled) 0 else start.coerceIn(items.indices), 0)
        player.shuffleModeEnabled = shuffled
        player.prepare()
        player.play()
        files.keepOnly(items.map { it.mediaId }.toSet())
    }

    /** Something another app wants to hear. [address] is a path when the file is on this phone, else a content address. */
    fun playExternal(address: String, title: String?) = command { player ->
        val item = queueItem(files, address, music.findAll(listOf(address))[address], 0, title)
        player.shuffleModeEnabled = false
        player.setMediaItem(item)
        player.prepare()
        player.play()
        files.keepOnly(setOf(item.mediaId))
    }

    /** Right after the current song, or at the end of the queue. Starts playing if nothing was there. */
    fun add(paths: List<String>, next: Boolean) = command { player ->
        if (player.mediaItemCount == 0) {
            play(paths)
            return@command
        }
        val songs = music.findAll(paths)
        val last = (0 until player.mediaItemCount).maxOf { player.getMediaItemAt(it).originalPosition }
        val items = paths.mapIndexed { i, path -> queueItem(files, path, songs[path], last + 1 + i) }
        player.addMediaItems(if (next) player.currentMediaItemIndex + 1 else player.mediaItemCount, items)
    }

    fun toggle() = command { Util.handlePlayPauseButtonAction(it) }

    fun pause() = command { it.pause() }

    fun next() = command { it.playFrom { seekToNext() } }

    /** Like everywhere else: back to the start of the song first, then to the one before. */
    fun previous() = command { it.playFrom { seekToPrevious() } }

    /** Swiping the cover always means the song before, however long this one has been playing. */
    fun previousSong() = command { it.playFrom { seekToPreviousMediaItem() } }

    fun playAt(index: Int) = command { player ->
        player.seekTo(index, 0)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
    }

    fun seekTo(fraction: Float) = command { player ->
        val duration = _state.value.durationMs
        if (duration > 0) player.goTo((fraction * duration).toLong())
    }

    fun seekToTime(millis: Long) = command { it.goTo(millis) }

    /** Until its file has been opened a song does not count as seekable and a plain seek is dropped without a word. A place to start from is always taken. */
    private fun MediaController.goTo(millis: Long) {
        val song = currentMediaItemIndex
        val unopened = !currentTimeline.isEmpty && currentTimeline.getWindow(song, Timeline.Window()).isPlaceholder
        if (unopened) seekTo(song, millis) else seekTo(millis)
    }

    fun toggleShuffle() = command { it.shuffleModeEnabled = !it.shuffleModeEnabled }

    fun cycleRepeat() = command {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun move(from: Int, to: Int) = command { if (from < it.mediaItemCount && to < it.mediaItemCount) it.moveMediaItem(from, to) }

    fun remove(id: String) = command { player ->
        (0 until player.mediaItemCount).firstOrNull { player.getMediaItemAt(it).mediaId == id }?.let(player::removeMediaItem)
    }

    /** Between 0 and 1, read whenever something is drawn. */
    fun progress(): Float {
        val duration = _state.value.durationMs
        return if (duration <= 0) 0f else (positionMs().toFloat() / duration).coerceIn(0f, 1f)
    }

    fun positionMs(): Long = connected?.currentPosition ?: 0

    private fun command(block: suspend (MediaController) -> Unit): Job {
        val target = controller
        return scope.launch { block(target.await()) }
    }

    /** A restored queue is idle until something is played. */
    private inline fun MediaController.playFrom(seek: MediaController.() -> Unit) {
        seek()
        if (playbackState == Player.STATE_IDLE) prepare()
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.contains(Player.EVENT_TIMELINE_CHANGED)) refreshQueue() else refresh()
        }
    }

    private fun refreshQueue() {
        val player = connected ?: return
        val queue = (0 until player.mediaItemCount).map { index ->
            val item = player.getMediaItemAt(index)
            val about = item.mediaMetadata
            QueueEntry(
                item.mediaId, files.pathOf(item.mediaId).orEmpty(), about.title?.toString().orEmpty(), about.artist?.toString(),
                about.albumTitle?.toString(), about.durationMs ?: 0,
            )
        }
        refresh(if (queue == _state.value.queue) _state.value.queue else queue)
    }

    private fun refresh(queue: List<QueueEntry> = _state.value.queue) {
        val player = connected ?: return
        val index = player.currentMediaItemIndex
        _state.value = PlaybackState(
            queue, index,
            playing = !Util.shouldShowPlayButton(player),
            durationMs = player.duration.takeIf { it > 0 } ?: queue.getOrNull(index)?.durationMs ?: 0,
            shuffled = player.shuffleModeEnabled,
            repeat = when (player.repeatMode) { Player.REPEAT_MODE_ALL -> Repeat.All; Player.REPEAT_MODE_ONE -> Repeat.One; else -> Repeat.Off },
        )
    }

    companion object {
        /** Starts [PlaybackService] if it is not alive. */
        suspend fun connect(context: Context): MediaController =
            MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync().await()
    }
}

internal suspend fun <T> ListenableFuture<T>.await(): T = suspendCancellableCoroutine { waiting ->
    addListener({
        try {
            waiting.resume(get())
        } catch (e: ExecutionException) {
            waiting.resumeWithException(e.cause ?: e)
        } catch (e: java.util.concurrent.CancellationException) {
            waiting.cancel(e)
        }
    }, MoreExecutors.directExecutor())
    waiting.invokeOnCancellation { cancel(true) }
}
