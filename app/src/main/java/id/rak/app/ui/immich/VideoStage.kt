package id.rak.app.ui.immich

import android.content.Context
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.extractor.text.SubtitleParser
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.data.cloud.immich.ImmichApi
import id.rak.app.data.cloud.immich.Shot
import id.rak.app.ui.theme.RakType
import kotlinx.coroutines.delay
import okhttp3.Call

/** A video of the library, straight from the server. It starts when asked to, and the music makes room for it. */
@OptIn(UnstableApi::class)
@Composable
fun VideoStage(shot: Shot, bars: Boolean, onTap: () -> Unit, web: Call.Factory) {
    var started by rememberSaveable(shot.id) { mutableStateOf(false) }
    val spoken = stringResource(R.string.immich_video_spoken, Formatters.date(shot.takenAt))
    Box(
        Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onTap).semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        if (!started) {
            Poster(shot)
            BigButton(R.drawable.ic_play_arrow_fill, R.string.viewer_play) { started = true }
        } else {
            Running(shot, bars, web)
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun Running(shot: Shot, bars: Boolean, web: Call.Factory) {
    val context = LocalContext.current
    var shape by remember { mutableFloatStateOf(0f) }
    var playing by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var length by remember { mutableLongStateOf(0) }
    var position by rememberSaveable { mutableLongStateOf(0) }
    val player = remember {
        videoPlayer(context, web).apply {
            setMediaItem(MediaItem.fromUri(ImmichApi.video(shot.id)), position)
            prepare()
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(size: VideoSize) { if (size.height > 0) shape = size.width * size.pixelWidthHeightRatio / size.height }
            override fun onPlayerError(error: PlaybackException) { failed = true }
            override fun onEvents(player: Player, events: Player.Events) {
                playing = !Util.shouldShowPlayButton(player)
                length = player.duration.coerceAtLeast(0)
                position = player.currentPosition
            }
        }
        player.addListener(listener)
        onDispose { player.release() }
    }
    LifecycleResumeEffect(player) {
        player.play()
        onPauseOrDispose { position = player.currentPosition; player.pause() }
    }
    LaunchedEffect(player, playing) { while (playing) { position = player.currentPosition; delay(250) } }

    if (shape == 0f) Poster(shot)
    AndroidView({ TextureView(it).also(player::setVideoTextureView) }, if (shape == 0f) Modifier.size(1.dp) else Modifier.aspectRatio(shape))
    if (failed) Text(stringResource(R.string.viewer_failed), color = Color.White, style = RakType.body)
    else AnimatedVisibility(bars || !playing, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            BigButton(if (playing) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, if (playing) R.string.viewer_pause else R.string.viewer_play) { Util.handlePlayPauseButtonAction(player) }
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val spoken = stringResource(R.string.viewer_position)
                Text(Formatters.duration(position), color = Color.White, style = RakType.rowMeta)
                Slider(
                    if (length > 0) (position.toFloat() / length).coerceIn(0f, 1f) else 0f, { position = (it * length).toLong(); player.seekTo(position) },
                    Modifier.weight(1f).padding(horizontal = 12.dp).semantics { contentDescription = spoken },
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.3f)),
                )
                Text(Formatters.duration(length), color = Color.White, style = RakType.rowMeta)
            }
        }
    }
}

@Composable
private fun BigButton(icon: Int, label: Int, onClick: () -> Unit) = IconButton(
    onClick, Modifier.size(72.dp), colors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.6f), contentColor = Color.White),
) { Icon(painterResource(icon), stringResource(label), Modifier.size(36.dp)) }

@UnstableApi
private fun videoPlayer(context: Context, web: Call.Factory): ExoPlayer {
    val renderers = RenderersFactory { handler, video, audio, _, _ ->
        arrayOf(
            MediaCodecVideoRenderer.Builder(context).setMediaCodecSelector(MediaCodecSelector.DEFAULT).setEventHandler(handler).setEventListener(video).setAllowedJoiningTimeMs(5_000).setMaxDroppedFramesToNotify(50).build(),
            MediaCodecAudioRenderer(context, MediaCodecSelector.DEFAULT, handler, audio),
        )
    }
    val formats = ExtractorsFactory { arrayOf<Extractor>(Mp4Extractor(SubtitleParser.Factory.UNSUPPORTED), FragmentedMp4Extractor(SubtitleParser.Factory.UNSUPPORTED), MatroskaExtractor(SubtitleParser.Factory.UNSUPPORTED)) }
    return ExoPlayer.Builder(context, renderers, ProgressiveMediaSource.Factory(OkHttpDataSource.Factory(web), formats))
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
        .setHandleAudioBecomingNoisy(true).build()
}
