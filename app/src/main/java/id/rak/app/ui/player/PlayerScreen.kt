package id.rak.app.ui.player

import androidx.activity.compose.LocalActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.lifecycleScope
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.data.db.SongEntity
import id.rak.app.playback.Repeat
import id.rak.app.ui.components.PlayButton
import id.rak.app.ui.components.Waveform
import id.rak.app.ui.components.yields
import id.rak.app.ui.theme.BACK_SHRINKS
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakMotion
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How far the song is, between 0 and 1. While a finger is on the waveform, that place is shown instead. */
@Stable
class PlayerPosition {
    var played by mutableFloatStateOf(0f)
    var scrub by mutableStateOf<Float?>(null)
    val shown get() = scrub ?: played
}

@Composable
fun rememberPlayerPosition(progress: () -> Float): PlayerPosition {
    val position = remember { PlayerPosition() }
    val read by rememberUpdatedState(progress)
    LifecycleStartEffect(position) {
        val reading = lifecycleScope.launch {
            while (true) {
                position.played = read()
                delay(250)
            }
        }
        onStopOrDispose { reading.cancel() } // nobody looks while the screen is off
    }
    return position
}

@Immutable
class PlayerActions(
    val toggle: () -> Unit = {},
    val next: () -> Unit = {},
    val previous: () -> Unit = {},
    val previousSong: () -> Unit = {},
    val seekTo: (Float) -> Unit = {},
    /** In milliseconds: a line of the lyrics knows its time, however long the song turns out to be. */
    val seekToTime: (Long) -> Unit = {},
    val toggleShuffle: () -> Unit = {},
    val cycleRepeat: () -> Unit = {},
    val like: (SongEntity) -> Unit = {},
    val openFolder: (PlayerSong) -> Unit = {},
    val openQueue: () -> Unit = {},
    val toggleLyrics: () -> Unit = {},
    val openSleep: () -> Unit = {},
    val openSound: () -> Unit = {},
    val openMenu: (PlayerSong) -> Unit = {},
)

private val MINI_COVER = 44.dp

/** The full player, growing out of the dock. Drawn over everything else, in the colours of the cover. */
@Composable
fun PlayerOverlay(state: PlayerUiState, sheet: PlayerSheet, position: PlayerPosition, actions: PlayerActions, lyrics: LyricsState? = null) {
    if (!sheet.visible) return
    PredictiveBackHandler(sheet.open) { gesture ->
        try {
            gesture.collect { sheet.peek(1f - it.progress * BACK_SHRINKS) }
            sheet.close()
        } catch (e: CancellationException) {
            sheet.open()
            throw e
        }
    }
    val covers by remember { derivedStateOf { sheet.progress > 0.5f } }
    LightSystemBarIcons(covers)
    val dock = LocalRakColors.current.surface
    val background by animateColorAsState(Color(state.colors.background), RakMotion.tint(), label = "playerBackground")
    val accent by animateColorAsState(Color(state.colors.accent), RakMotion.tint(), label = "playerAccent")
    val onAccent by animateColorAsState(Color(state.colors.onAccent), RakMotion.tint(), label = "playerOnAccent")
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Box(
            Modifier
                .fillMaxSize()
                .testTag("player")
                .graphicsLayer {
                    val progress = sheet.progress
                    alpha = (progress * 10f).coerceAtMost(1f)
                    clip = true
                    shape = Grown(lerp(sheet.dockTop, 0f, progress), lerp(28.dp.toPx(), 0f, ((progress - 0.8f) / 0.2f).coerceIn(0f, 1f)))
                }
                .drawBehind { drawRect(lerp(dock, background, (sheet.progress * 1.6f).coerceAtMost(1f))) }
                .nestedScroll(sheet.nestedScroll),
        ) {
            PlayerContent(state, sheet, position, actions, lyrics, accent, onAccent)
        }
    }
}

/** Sizes that make the player fit on a small phone without scrolling. */
private class Fit(val cover: Dp, val top: Dp, val gap: Dp, val button: Dp)

@Composable
private fun PlayerContent(state: PlayerUiState, sheet: PlayerSheet, position: PlayerPosition, actions: PlayerActions, lyrics: LyricsState?, accent: Color, onAccent: Color) {
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val wide = maxWidth > maxHeight
        val low = maxHeight < 740.dp
        val top = if (low) 12.dp else 28.dp
        val gap = if (low) 16.dp else 24.dp
        val button = if (low) 72.dp else 88.dp
        val others = 60.dp + top + gap + 8.dp + 60.dp + gap + 86.dp + gap + button + 72.dp
        val cover = if (wide) (maxHeight - 88.dp).coerceIn(120.dp, 296.dp) else minOf(maxHeight - others, maxWidth - 96.dp).coerceIn(140.dp, 296.dp)
        val fit = Fit(cover, top, gap, button)
        val fades = Modifier.graphicsLayer {
            alpha = ((sheet.progress - 0.35f) / 0.65f).coerceIn(0f, 1f)
            translationY = (1f - sheet.progress) * 64.dp.toPx()
        }
        val height = maxHeight
        val width = maxWidth
        val scroll = rememberScrollState()
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f)) {
                    TopBar(state, sheet, actions, fades)
                    Covers(state, sheet, fit, room = width / 2 - RakSpace.edge, actions, position, lyrics)
                }
                Column(Modifier.weight(1f).verticalScroll(scroll, overscrollEffect = null).heightIn(min = height), verticalArrangement = Arrangement.Center) {
                    Controls(state, position, actions, fit, accent, onAccent, fades)
                    Extras(state, actions, lyrics != null, accent, fades)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(scroll, overscrollEffect = null).heightIn(min = height), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    TopBar(state, sheet, actions, fades)
                    Spacer(Modifier.height(fit.top))
                    Covers(state, sheet, fit, room = width - RakSpace.edge, actions, position, lyrics)
                    Controls(state, position, actions, fit, accent, onAccent, fades)
                }
                Extras(state, actions, lyrics != null, accent, fades)
            }
        }
    }
}

@Composable
private fun TopBar(state: PlayerUiState, sheet: PlayerSheet, actions: PlayerActions, modifier: Modifier) {
    val song = state.current
    Row(modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(sheet::close, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_keyboard_arrow_down), stringResource(R.string.player_close)) }
        val source = @Composable {
            Text(stringResource(if (song.isFile) R.string.player_from_folder else if (song.isInDrive) R.string.player_from_drive else R.string.player_from_other_app), style = RakType.rowMeta, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center)
        }
        if (song.isFile) {
            Column(
                Modifier.weight(1f).clip(RakShape.box).clickable(role = Role.Button, onClickLabel = stringResource(R.string.action_show_in_folder)) { actions.openFolder(song) }.defaultMinSize(minHeight = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                source()
                Text(song.folder.substringAfterLast('/'), style = RakType.crumbHere, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { source() }
        }
        IconButton({ actions.openMenu(song) }, Modifier.size(48.dp), enabled = song.isFile) {
            if (song.isFile) Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.action_song_menu))
        }
    }
}

/** Starts as the little cover in the dock and ends at its place here. Only its layer moves, nothing is laid out again. */
@Composable
private fun Covers(state: PlayerUiState, sheet: PlayerSheet, fit: Fit, room: Dp, actions: PlayerActions, position: PlayerPosition, lyrics: LyricsState?) {
    val reading by animateFloatAsState(if (lyrics == null) 0f else 1f, RakMotion.fade(), label = "lyrics")
    // On its way back into the dock the cover is needed again.
    val opened = { ((sheet.progress - 0.6f) / 0.4f).coerceIn(0f, 1f) }
    var place by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.padding(start = RakSpace.edge).onPlaced { place = it.positionInRoot() }) {
        CoverStack(
            state, fit.cover, room, spines = opened,
            onNext = actions.next, onPrevious = actions.previousSong, onQueue = actions.openQueue,
            (if (lyrics == null) Modifier else Modifier.clearAndSetSemantics { }).graphicsLayer {
                val progress = sheet.progress
                alpha = 1f - reading * opened()
                transformOrigin = TransformOrigin(0f, 0f)
                val scale = lerp(MINI_COVER / fit.cover, 1f, progress)
                scaleX = scale
                scaleY = scale
                translationX = (sheet.miniCover.x - place.x) * (1f - progress)
                translationY = (sheet.miniCover.y - place.y) * (1f - progress)
            },
        )
        if (lyrics != null) {
            LyricsPane(
                lyrics, position = { (position.shown * state.durationMs).toLong() }, onSeek = actions.seekToTime,
                Modifier.size(room - RakSpace.edge, fit.cover).graphicsLayer { alpha = reading * opened() },
            )
        }
    }
}

@Composable
private fun Controls(state: PlayerUiState, position: PlayerPosition, actions: PlayerActions, fit: Fit, accent: Color, onAccent: Color, modifier: Modifier) {
    val song = state.current
    Column(modifier) {
        Row(Modifier.padding(start = RakSpace.edge, end = 12.dp, top = fit.gap + 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Crossfade(song, Modifier.weight(1f), label = "song") { shown ->
                Column(Modifier.fillMaxWidth()) {
                    Text(shown.title, Modifier.semantics { heading() }.testTag("player-title"), style = RakType.playerTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        shown.artist ?: stringResource(R.string.music_unknown_artist), Modifier.padding(top = 2.dp),
                        style = RakType.playerArtist, color = Color.White.copy(alpha = 0.88f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (song.song != null) {
                val liked = song.song.likedAt != null
                IconToggleButton(liked, { actions.like(song.song) }, Modifier.size(48.dp), colors = IconButtonDefaults.iconToggleButtonColors(contentColor = Color.White, checkedContentColor = Color.White)) {
                    val beat = rememberBeat(liked, song.path)
                    Icon(
                        painterResource(if (liked) R.drawable.ic_favorite_fill else R.drawable.ic_favorite), stringResource(R.string.action_like),
                        Modifier.size(26.dp).graphicsLayer { scaleX = beat.value; scaleY = beat.value },
                    )
                }
            }
        }
        val length = Formatters.duration(state.durationMs)
        val resources = LocalResources.current
        Waveform(
            state.samples, { position.shown }, Modifier.fillMaxWidth().padding(start = RakSpace.edge, end = RakSpace.edge, top = fit.gap),
            onSeek = { position.played = it; actions.seekTo(it) }, onScrub = { position.scrub = it },
            description = stringResource(R.string.player_position), spokenPosition = { resources.getString(R.string.player_position_spoken, position.elapsed(state.durationMs), length) },
            played = accent, remaining = Color.White.copy(alpha = 0.34f),
        )
        Row(Modifier.fillMaxWidth().padding(start = RakSpace.edge, end = RakSpace.edge, top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Elapsed(position, state.durationMs)
            Text(length, style = RakType.rowMeta)
        }
        Row(Modifier.fillMaxWidth().padding(start = RakSpace.edge, end = RakSpace.edge, top = fit.gap), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            SideButton(R.drawable.ic_skip_previous_fill, R.string.action_previous, fit.button, Modifier.weight(1f), actions.previous)
            PlayButton(state.playing, actions.toggle, size = DpSize(140.dp, fit.button), iconSize = 36.dp, container = accent, content = onAccent)
            SideButton(R.drawable.ic_skip_next_fill, R.string.action_next, fit.button, Modifier.weight(1f), actions.next)
        }
    }
}

/** The heart beats once when a song is liked, not when a liked one comes up. */
@Composable
private fun rememberBeat(liked: Boolean, song: String): Animatable<Float, *> {
    val beat = remember(song) { Animatable(1f) }
    var before by remember(song) { mutableStateOf(liked) }
    LaunchedEffect(liked, song) {
        val fresh = liked && !before
        before = liked
        if (!fresh) return@LaunchedEffect
        beat.snapTo(0.6f)
        beat.animateTo(1f, RakMotion.press())
    }
    return beat
}

private fun PlayerPosition.elapsed(durationMs: Long) = Formatters.duration((shown * durationMs).toLong())

/** By itself, so that a second that passes builds these few letters again and nothing around them. */
@Composable
private fun Elapsed(position: PlayerPosition, durationMs: Long) {
    val text by remember(durationMs) { derivedStateOf { position.elapsed(durationMs) } }
    Text(text, style = RakType.rowMeta)
}

@Composable
private fun SideButton(icon: Int, label: Int, height: Dp, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.yields(source).height(height).clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.16f)).clickable(role = Role.Button, interactionSource = source, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), stringResource(label), Modifier.size(28.dp)) }
}

@Composable
private fun Extras(state: PlayerUiState, actions: PlayerActions, lyrics: Boolean, accent: Color, modifier: Modifier) {
    Row(modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        ExtraButton(R.drawable.ic_shuffle, stringResource(R.string.action_shuffle), stringResource(if (state.shuffled) R.string.state_on else R.string.state_off), state.shuffled, accent, actions.toggleShuffle)
        ExtraButton(
            if (state.repeat == Repeat.One) R.drawable.ic_repeat_one else R.drawable.ic_repeat, stringResource(R.string.action_repeat),
            stringResource(when (state.repeat) { Repeat.Off -> R.string.state_off; Repeat.All -> R.string.state_repeat_all; Repeat.One -> R.string.state_repeat_one }),
            state.repeat != Repeat.Off, accent, actions.cycleRepeat,
        )
        ExtraButton(R.drawable.ic_lyrics, stringResource(R.string.lyrics_title), stringResource(if (lyrics) R.string.state_on else R.string.state_off), lyrics, accent, actions.toggleLyrics)
        ExtraButton(R.drawable.ic_equalizer, stringResource(R.string.sound_title), stringResource(if (state.tuned) R.string.state_on else R.string.state_off), state.tuned, accent, actions.openSound)
        ExtraButton(R.drawable.ic_bedtime, stringResource(R.string.sleep_title), stringResource(if (state.sleeping) R.string.state_on else R.string.state_off), state.sleeping, accent, actions.openSleep)
        ExtraButton(R.drawable.ic_queue_music, stringResource(R.string.queue_title), null, on = false, accent, actions.openQueue)
    }
}

/** What is switched on gets the accent colour and a filled circle, so it does not depend on seeing colours. */
@Composable
private fun ExtraButton(icon: Int, label: String, state: String?, on: Boolean, accent: Color, onClick: () -> Unit) {
    val container by animateColorAsState(Color.White.copy(alpha = if (on) 0.16f else 0f), RakMotion.fade(), label = "extraFill")
    val content by animateColorAsState(if (on) accent else Color.White, RakMotion.fade(), label = "extraIcon")
    IconButton(
        onClick,
        Modifier.size(48.dp).semantics {
            contentDescription = label
            if (state != null) stateDescription = state
        },
        colors = IconButtonDefaults.iconButtonColors(containerColor = container, contentColor = content),
    ) { Icon(painterResource(icon), contentDescription = null) }
}

/** The window from [top] down, with round upper corners. */
private class Grown(private val top: Float, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val corner = CornerRadius(radius)
        return Outline.Rounded(RoundRect(Rect(0f, top.coerceAtMost(size.height), size.width, size.height), topLeft = corner, topRight = corner))
    }
}

/** The player is dark in every theme, so clock and battery have to be light on it. */
@Composable
internal fun LightSystemBarIcons(on: Boolean) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    DisposableEffect(on) {
        val bars = WindowCompat.getInsetsController(window, view)
        val status = bars.isAppearanceLightStatusBars
        val navigation = bars.isAppearanceLightNavigationBars
        if (on) {
            bars.isAppearanceLightStatusBars = false
            bars.isAppearanceLightNavigationBars = false
        }
        onDispose {
            if (on) {
                bars.isAppearanceLightStatusBars = status
                bars.isAppearanceLightNavigationBars = navigation
            }
        }
    }
}
