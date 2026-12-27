package id.rak.app.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.core.FileKind
import id.rak.app.data.db.SongEntity
import id.rak.app.playback.sound.SoundSettings
import id.rak.app.playback.sound.SoundSettings.Companion.MAX_GAIN
import id.rak.app.ui.components.CoverArt
import id.rak.app.ui.components.FadingText
import id.rak.app.ui.components.PlayButton
import id.rak.app.ui.components.rememberRise
import id.rak.app.ui.components.risen
import id.rak.app.ui.components.yields
import id.rak.app.ui.music.artwork
import id.rak.app.ui.music.cover
import id.rak.app.ui.sound.label
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakMotion
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType
import id.rak.app.ui.theme.SpineColor
import id.rak.app.ui.theme.hasLargeText

/** The library in one line. [last] is the song heard last, null when none was. */
@Immutable
data class MusicSummary(val songs: Int, val last: SongEntity?, val first: SongEntity)

/** What utiefile does besides keeping files, and how each of it stands. */
@Composable
internal fun Features(state: HomeUiState?, actions: HomeActions) = Column(Modifier.padding(horizontal = RakSpace.edge), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val spines = LocalRakColors.current.spines
    val sound = state?.sound
    val soundLine = if (sound == null) "" else if (!sound.equalizer) stringResource(R.string.state_off) else stringResource(sound.preset?.label ?: R.string.sound_own)
    val equalizer = @Composable { modifier: Modifier -> FeatureCard(stringResource(R.string.sound_equalizer), soundLine, spines.getValue(FileKind.Audio), actions.openSound, modifier) { Bands(sound, it) } }
    val shrink = @Composable { modifier: Modifier -> FeatureCard(stringResource(R.string.home_shrink), stringResource(R.string.home_shrink_detail), spines.getValue(FileKind.Photo), actions.openShrink, modifier) { Smaller(it) } }
    val send = @Composable { modifier: Modifier -> FeatureCard(stringResource(R.string.home_send), stringResource(R.string.home_send_detail), spines.getValue(FileKind.Other), actions.openSend, modifier) { Waves(it) } }
    val vault = @Composable { modifier: Modifier -> FeatureCard(stringResource(R.string.vault_title), stringResource(R.string.vault_place), spines.getValue(FileKind.App), actions.openVault, modifier) { Safe(it) } }
    if (hasLargeText()) {
        for (card in listOf(equalizer, shrink, send, vault)) card(Modifier.fillMaxWidth())
    } else {
        for (pair in listOf(listOf(equalizer, shrink), listOf(send, vault))) Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (card in pair) card(Modifier.weight(1f).fillMaxHeight())
        }
    }
}

/** A picture on a board, like the shelf above it, and what it stands for. */
@Composable
private fun FeatureCard(name: String, detail: String, look: SpineColor, onClick: () -> Unit, modifier: Modifier, picture: @Composable (Modifier) -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        modifier.yields(source).clip(RakShape.action).background(look.fill).clickable(role = Role.Button, interactionSource = source, onClick = onClick)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
    ) {
        picture(Modifier.fillMaxWidth().height(64.dp))
        Box(Modifier.fillMaxWidth().height(3.dp).background(look.on))
        Text(name, Modifier.padding(top = 10.dp), style = RakType.section, color = look.on)
        FadingText(detail, RakType.rowMeta, color = look.on)
    }
}

/** A picture that ends up smaller than the frame it came in. */
@Composable
private fun Smaller(modifier: Modifier) {
    val rise = rememberRise(true, ready = true)
    val spine = LocalRakColors.current.spines.getValue(FileKind.Photo)
    Canvas(modifier.clipToBounds()) {
        val shrunk = risen(rise.value, 0, 1)
        val frame = Size(76.dp.toPx(), 56.dp.toPx())
        val at = Offset((size.width - frame.width) / 2, size.height - frame.height)
        val dash = 5.dp.toPx()
        val line = 2.dp.toPx()
        drawRoundRect(spine.on.copy(alpha = 0.55f), at + Offset(line / 2, line / 2), Size(frame.width - line, frame.height), CornerRadius(5.dp.toPx()), Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))))
        val scale = 1f - 0.42f * shrunk
        scale(scale, Offset(at.x, size.height)) {
            drawRoundRect(Color.White, at, frame, CornerRadius(5.dp.toPx()))
            val inner = 5.dp.toPx()
            clipRect(at.x + inner, at.y + inner, at.x + frame.width - inner, size.height - inner) {
                drawRect(spine.fill)
                drawCircle(Color.White, 6.dp.toPx(), at + Offset(20.dp.toPx(), 19.dp.toPx()))
                drawPath(Path().apply { moveTo(at.x, size.height); lineTo(at.x + 30.dp.toPx(), at.y + 28.dp.toPx()); lineTo(at.x + 44.dp.toPx(), at.y + 42.dp.toPx()); lineTo(at.x + 56.dp.toPx(), at.y + 22.dp.toPx()); lineTo(at.x + 90.dp.toPx(), size.height); close() }, Color.White)
            }
        }
    }
}

/** What goes out over the air: half circles that spread from the board. */
@Composable
private fun Waves(modifier: Modifier) {
    val rise = rememberRise(true, ready = true)
    val on = LocalRakColors.current.spines.getValue(FileKind.Other).on
    Canvas(modifier.clipToBounds()) {
        val middle = Offset(size.width / 2, size.height)
        val line = 7.dp.toPx()
        drawCircle(on, 9.dp.toPx(), middle)
        for (ring in 1..3) {
            val out = risen(rise.value, ring, 4)
            drawCircle(on.copy(alpha = (1f - 0.24f * (ring - 1)) * out), (9 + 16 * ring).dp.toPx() * (0.6f + 0.4f * out), middle, style = Stroke(line))
        }
    }
}

/** The door of a safe. Its wheel turns shut when it first comes up. */
@Composable
private fun Safe(modifier: Modifier) {
    val rise = rememberRise(true, ready = true)
    val spine = LocalRakColors.current.spines.getValue(FileKind.App)
    Canvas(modifier.clipToBounds()) {
        val door = Size(78.dp.toPx(), 60.dp.toPx())
        val at = Offset((size.width - door.width) / 2, size.height - door.height)
        drawRoundRect(spine.on, at, Size(door.width, door.height + 8.dp.toPx()), CornerRadius(7.dp.toPx()))
        val middle = Offset(at.x + door.width / 2, at.y + door.height / 2)
        for (hinge in listOf(0.28f, 0.72f)) drawRoundRect(spine.fill, Offset(at.x + 6.dp.toPx(), at.y + door.height * hinge - 5.dp.toPx()), Size(4.dp.toPx(), 10.dp.toPx()), CornerRadius(2.dp.toPx()))
        rotate(-150f * (1f - risen(rise.value, 0, 1)), middle) {
            for (spoke in 0..2) rotate(60f * spoke, middle) { drawRoundRect(spine.fill, middle - Offset(21.dp.toPx(), 2.dp.toPx()), Size(42.dp.toPx(), 4.dp.toPx()), CornerRadius(2.dp.toPx())) }
            drawCircle(spine.fill, 13.dp.toPx(), middle)
            drawCircle(spine.on, 7.dp.toPx(), middle)
        }
    }
}

/** The bands as they are set right now. Pale while the equalizer is off. */
@Composable
private fun Bands(sound: SoundSettings?, modifier: Modifier) {
    val rise = rememberRise(true, ready = sound != null)
    val on = LocalRakColors.current.spines.getValue(FileKind.Audio).on
    val heights = SoundSettings.BANDS.indices.map { band -> animateFloatAsState(((sound?.gains?.get(band) ?: 0) + MAX_GAIN) / (2f * MAX_GAIN), RakMotion.select(), label = "homeBand") }
    val strength = animateFloatAsState(if (sound?.equalizer == true) 1f else 0.5f, RakMotion.fade(), label = "homeBands")
    Canvas(modifier) {
        val gap = 6.dp.toPx()
        val width = (size.width - gap * (heights.size - 1)) / heights.size
        val round = CornerRadius(3.dp.toPx())
        heights.forEachIndexed { band, height ->
            val x = band * (width + gap)
            drawRoundRect(on.copy(alpha = 0.16f), Offset(x, 0f), Size(width, size.height), round)
            val tall = size.height * height.value.coerceIn(0.06f, 1f) * risen(rise.value, band, heights.size)
            drawRoundRect(on.copy(alpha = strength.value), Offset(x, size.height - tall), Size(width, tall), round)
        }
    }
}

/** The song heard last, in the colours of its cover, and the way back into it. */
@Composable
internal fun MusicCard(music: MusicSummary, actions: HomeActions) {
    val shown = music.last ?: music.first
    val colors by produceState(shown.artwork.colors, shown.path) { actions.colorsOf(shown.cover)?.let { value = it } }
    val ground by animateColorAsState(Color(colors.background), RakMotion.tint(), label = "musicGround")
    val accent by animateColorAsState(Color(colors.accent), RakMotion.tint(), label = "musicAccent")
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = RakSpace.edge).yields(source).clip(RakShape.fab).background(ground).clickable(role = Role.Button, interactionSource = source, onClick = actions.openMusic)
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArt(shown.cover, shown.artwork, Modifier.width(if (hasLargeText()) 96.dp else 132.dp).fillMaxHeight())
        Column(Modifier.weight(1f).defaultMinSize(minHeight = 132.dp).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                FadingText(music.last?.title ?: stringResource(R.string.home_music_unplayed), RakType.section, color = Color.White, maxLines = 2)
                val detail = if (music.last == null) stringResource(R.string.home_music_start) else music.last.artist ?: stringResource(R.string.music_unknown_artist)
                FadingText(detail, RakType.rowMeta, color = Color.White.copy(alpha = 0.86f), maxLines = if (hasLargeText()) 2 else 1)
            }
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (music.last != null) PlayButton(actions.playing, { actions.resume(music.last) }, size = DpSize(64.dp, 48.dp), playingRadius = 16.dp, iconSize = 28.dp, container = accent, content = Color(colors.onAccent))
                val press = remember { MutableInteractionSource() }
                val fill = if (music.last == null) accent else Color.White.copy(alpha = 0.16f)
                Box(
                    Modifier.yields(press).size(if (music.last == null) 64.dp else 48.dp, 48.dp).clip(RakShape.full).background(fill).clickable(role = Role.Button, interactionSource = press, onClick = actions.shuffleAll),
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(R.drawable.ic_shuffle), stringResource(R.string.music_shuffle_all), tint = if (music.last == null) Color(colors.onAccent) else Color.White) }
            }
        }
    }
}
