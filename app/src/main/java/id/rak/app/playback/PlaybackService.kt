package id.rak.app.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.annotation.VisibleForTesting
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.amr.AmrExtractor
import androidx.media3.extractor.flac.FlacExtractor
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.extractor.ogg.OggExtractor
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.ts.AdtsExtractor
import androidx.media3.extractor.wav.WavExtractor
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import id.rak.app.AppContainer
import okhttp3.Call
import androidx.media3.datasource.okhttp.OkHttpDataSource
import id.rak.app.MainActivity
import id.rak.app.playback.sound.SoundProcessor
import id.rak.app.playback.sound.SoundSink
import id.rak.app.R
import id.rak.app.RakApp
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Owns the player. Lives on while music plays, also without a screen. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var container: AppContainer
    private lateinit var player: ExoPlayer
    private var session: MediaSession? = null
    private val sound = SoundProcessor()

    @VisibleForTesting internal var pausesOnUnplug: Boolean? = null
        private set

    override fun onCreate() {
        super.onCreate()
        container = (application as RakApp).container
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).setChannelName(R.string.channel_playback).build().apply { setSmallIcon(R.drawable.ic_music_note_fill) },
        )
        player = buildPlayer(this, container.queueFiles, sound) { container.cloud.http.client }
        val open = Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN_PLAYER)
        session = MediaSession.Builder(this, player)
            .setCallback(Callback())
            .setSessionActivity(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build()
        player.addListener(Keeper())
        container.sleepTimer.sleeper = FadingPlayer(player)
        scope.launch { container.queueFiles.changes.collect(::onFilesChanged) }
        scope.launch { restore() }
        scope.launch { container.sound.state.collect { if (it != null) sound.settings = it } }
        scope.launch {
            container.settings.settings.map { it.pauseOnUnplug }.distinctUntilChanged().collect {
                pausesOnUnplug = it
                player.setHandleAudioBecomingNoisy(it)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        if (player.mediaItemCount > 0) savePlace(container.scope) // this service's own scope ends here
        scope.cancel()
        container.sleepTimer.sleeper = null
        session?.release()
        session = null
        player.release()
        super.onDestroy()
    }

    /** Left idle on purpose: no file is opened and no notification appears until someone presses play. */
    private suspend fun restore() {
        val saved = resumable() ?: return
        if (player.mediaItemCount > 0) return // someone was faster and started something new
        player.shuffleModeEnabled = container.queueStore.load()?.place?.shuffled ?: false
        player.setMediaItems(saved.mediaItems, saved.startIndex, saved.startPositionMs)
    }

    private suspend fun resumable(): MediaSession.MediaItemsWithStartPosition? {
        val saved = container.queueStore.load() ?: return null
        val songs = container.music.findAll(saved.entries.map { it.path })
        player.repeatMode = saved.place.repeatMode
        val items = saved.entries.map { queueItem(container.queueFiles, it.path, songs[it.path], it.originalPosition) }
        return MediaSession.MediaItemsWithStartPosition(items, saved.place.index, saved.place.positionMs)
    }

    private fun onFilesChanged(change: QueueFiles.Change) {
        for (index in player.mediaItemCount - 1 downTo 0) if (player.getMediaItemAt(index).mediaId in change.gone) player.removeMediaItem(index)
        saveQueue()
    }

    private var savingQueue: Job? = null

    private fun saveQueue() {
        savingQueue?.cancel()
        savingQueue = scope.launch {
            delay(300) // dragging a song through the queue is many small changes
            val entries = (0 until player.mediaItemCount).mapNotNull { index ->
                val item = player.getMediaItemAt(index)
                container.queueFiles.pathOf(item.mediaId)?.let { QueueStore.Entry(it, item.originalPosition) }
            }
            container.queueStore.saveQueue(entries)
        }
        savePlace(scope)
    }

    private fun savePlace(scope: CoroutineScope) {
        // A song that was heard to its end starts again; at its last second there is nothing left to play.
        val position = if (player.playbackState == Player.STATE_ENDED) 0 else player.currentPosition.coerceAtLeast(0)
        val place = QueueStore.Place(player.currentMediaItemIndex, position, player.shuffleModeEnabled, player.repeatMode)
        scope.launch { container.queueStore.savePlace(place) }
    }

    private inner class Callback : MediaSession.Callback {
        /** Only the ids travel between processes reliably, so the address is put back here. */
        override fun onAddMediaItems(session: MediaSession, controller: MediaSession.ControllerInfo, items: List<MediaItem>): ListenableFuture<List<MediaItem>> =
            Futures.immediateFuture(items.mapNotNull { item -> container.queueFiles.pathOf(item.mediaId)?.let { item.buildUpon().setUri(entryUri(item.mediaId, it)).build() } })

        /** A headset button while utiefile is not running. */
        override fun onPlaybackResumption(session: MediaSession, controller: MediaSession.ControllerInfo, isForPlayback: Boolean): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val result = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
            scope.launch { resumable()?.let(result::set) ?: result.setException(UnsupportedOperationException("Nothing to resume")) }
            return result
        }
    }

    /** Remembers the queue, counts plays and gets over files that cannot be played. */
    private inner class Keeper : Player.Listener {
        private var counted: String? = null
        private var ticking: Job? = null
        private var failures = 0

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) saveQueue()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) counted = null
            // Wi-Fi must not fall asleep under a song that comes over it.
            val streams = mediaItem?.let { container.queueFiles.pathOf(it.mediaId) }?.startsWith("https://") == true
            player.setWakeMode(if (streams) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL)
            savePlace(scope)
            count()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            ticking?.cancel()
            savePlace(scope)
            if (!isPlaying) return
            failures = 0
            count()
            ticking = scope.launch {
                while (true) {
                    delay(5_000)
                    savePlace(scope)
                }
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) container.sleepTimer.onStoppedAtEnd()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) container.sleepTimer.onStoppedAtEnd() // it was the last song
        }

        override fun onRepeatModeChanged(repeatMode: Int) = savePlace(scope)

        /** Whoever asked for it, the queue itself is put in the new order, so that everyone sees what comes next. */
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            // Not from inside this callback: the session is still telling its controllers about the old queue.
            scope.launch(Dispatchers.Main) { matchOrder() }
        }

        override fun onPlayerError(error: PlaybackException) {
            player.currentMediaItem?.let { container.queueFiles.reportUnplayable(it.mediaMetadata.title?.toString().orEmpty()) }
            // Someone who plays a folder wants to hear the rest of it. Stop when nothing at all works.
            if (player.hasNextMediaItem() && player.repeatMode != Player.REPEAT_MODE_ONE && ++failures < player.mediaItemCount) {
                player.seekToNextMediaItem()
                player.prepare()
            }
        }

        private fun count() {
            val id = player.currentMediaItem?.mediaId ?: return
            if (!player.isPlaying || id == counted) return
            counted = id
            val path = container.queueFiles.pathOf(id) ?: return
            scope.launch { container.music.markPlayed(path) }
        }
    }

    private class FadingPlayer(private val player: ExoPlayer) : Sleeper {
        override var volume by player::volume
        override var stopAtEnd by player::pauseAtEndOfMediaItems
        override val untilEnd get() = player.duration.takeIf { it > 0 }?.let { it - player.currentPosition }
        override fun pause() = player.pause()
    }

    private fun matchOrder() {
        savePlace(scope)
        val items = (0 until player.mediaItemCount).map(player::getMediaItemAt)
        val inOrder = items.zipWithNext().all { (a, b) -> a.originalPosition <= b.originalPosition }
        if (player.shuffleModeEnabled != inOrder || items.size < 2) return
        val index = player.currentMediaItemIndex
        val target = if (inOrder) shuffledAround(items, index) else items.sortedBy { it.originalPosition }
        val at = target.indexOf(items[index])
        player.removeMediaItems(index + 1, player.mediaItemCount)
        player.removeMediaItems(0, index)
        player.addMediaItems(target.subList(at + 1, target.size))
        player.addMediaItems(0, target.subList(0, at))
    }

    companion object {
        /** Audio only: the parts for video, subtitles and streaming protocols stay out of the APK. */
        internal fun buildPlayer(context: Context, files: QueueFiles, sound: SoundProcessor, web: () -> Call.Factory): ExoPlayer {
            // Songs from Drive take the one way out that there is. It is built when the first of them is played.
            val outside = OkHttpDataSource.Factory { request -> web().newCall(request) }
            val sources = ResolvingDataSource.Factory(DefaultDataSource.Factory(context, outside)) { spec ->
                if (spec.uri.scheme != ENTRY_SCHEME) return@Factory spec
                val path = files.pathOf(spec.uri.authority.orEmpty()) ?: throw FileNotFoundException()
                spec.withUri(if ("://" in path) Uri.parse(path) else Uri.fromFile(File(path)))
            }
            val audioOnly = RenderersFactory { handler, _, audioListener, _, _ ->
                val speaker = SoundSink(DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(sound)).build(), sound)
                arrayOf(MediaCodecAudioRenderer(context, MediaCodecSelector.DEFAULT, handler, audioListener, speaker))
            }
            return ExoPlayer.Builder(context, audioOnly, ProgressiveMediaSource.Factory(sources, extractors))
                .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_LOCAL)
                .build()
                .apply { setShuffleOrder(ShuffleOrder.UnshuffledShuffleOrder(0)) } // see onShuffleModeEnabledChanged
        }

        private val extractors = ExtractorsFactory {
            arrayOf<Extractor>(
                Mp3Extractor(Mp3Extractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING), FlacExtractor(), WavExtractor(), OggExtractor(),
                Mp4Extractor(SubtitleParser.Factory.UNSUPPORTED), FragmentedMp4Extractor(SubtitleParser.Factory.UNSUPPORTED),
                AdtsExtractor(AdtsExtractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING), AmrExtractor(AmrExtractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING),
                MatroskaExtractor(SubtitleParser.Factory.UNSUPPORTED),
            )
        }
    }
}
