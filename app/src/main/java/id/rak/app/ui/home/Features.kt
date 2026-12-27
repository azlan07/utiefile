package id.rak.app.ui.home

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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.core.FileKind
import id.rak.app.core.Formatters
import id.rak.app.data.db.SongEntity
import id.rak.app.playback.sound.SoundSettings
import id.rak.app.playback.sound.SoundSettings.Companion.MAX_GAIN
import id.rak.app.ui.components.CoverArt
import id.rak.app.ui.components.FadingText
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
    val pdfs = state?.pdfs
    val pdfLine = when (pdfs) {
        null -> stringResource(R.string.info_counting)
        0 -> stringResource(R.string.home_pdf_none)
        else -> stringResource(R.string.count_files, Formatters.count(pdfs))
    }
    val sound = state?.sound
    val soundLine = if (sound == null) "" else if (!sound.equalizer) stringResource(R.string.state_off) else stringResource(sound.preset?.label ?: R.string.sound_own)
    val pdf = @Composable { modifier: Modifier -> FeatureCard(stringResource(R.string.kind_pdf), pdfLine, spines.getValue(FileKind.Document), actions.openPdfs, modifier) { Sheets(it) } }
    val equalizer = @Composable { modifier: Modifier -> FeatureCard(stringResource(R.string.sound_equalizer), soundLine, spines.getValue(FileKind.Audio), actions.openSound, modifier) { Bands(sound, it) } }
    if (hasLargeText()) {
        pdf(Modifier.fillMaxWidth())
        equalizer(Modifier.fillMaxWidth())
    } else {
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pdf(Modifier.weight(1f).fillMaxHeight())
            equalizer(Modifier.weight(1f).fillMaxHeight())
        }
    }
    state?.music?.let { MusicCard(it, actions) }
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

/** Three pages that fan out when they first come up. */
@Composable
private fun Sheets(modifier: Modifier) {
    val rise = rememberRise(true, ready = true)
    val spines = LocalRakColors.current.spines
    val title = spines.getValue(FileKind.Video).fill
    Canvas(modifier.clipToBounds()) { // they stand behind the board
        val open = risen(rise.value, 0, 1)
        for (side in listOf(-1, 1)) translate(side * 20.dp.toPx() * open) { rotate(side * 9f * open, Offset(size.width / 2, size.height)) { sheet(null, Color.Black.copy(alpha = 0.12f)) } }
        sheet(title, Color.Black.copy(alpha = 0.22f))
    }
}

private fun DrawScope.sheet(title: Color?, lines: Color) {
    val page = Size(42.dp.toPx(), 56.dp.toPx())
    val at = Offset((size.width - page.width) / 2, size.height - page.height)
    val round = CornerRadius(4.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = 0.16f), at - Offset(1.dp.toPx(), 1.dp.toPx()), Size(page.width + 2.dp.toPx(), page.height + 1.dp.toPx()), round) // tells white from white
    drawRoundRect(Color.White, at, page, round)
    val left = at.x + 7.dp.toPx()
    val height = 3.dp.toPx()
    if (title != null) drawRect(title, Offset(left, at.y + 9.dp.toPx()), Size(16.dp.toPx(), 5.dp.toPx()))
    for ((index, width) in listOf(28, 28, 22, 28).withIndex()) drawRect(lines, Offset(left, at.y + (20 + index * 8).dp.toPx()), Size(width.dp.toPx(), height))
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

@Composable
private fun MusicCard(music: MusicSummary, actions: HomeActions) {
    val colors = LocalRakColors.current
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().yields(source).clip(RakShape.action).background(colors.surfaceHigh).clickable(role = Role.Button, interactionSource = source, onClick = actions.openMusic)
            .defaultMinSize(minHeight = 72.dp).padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shown = music.last ?: music.first
        CoverArt(shown.cover, shown.artwork, Modifier.size(48.dp).clip(RakShape.tile))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(stringResource(R.string.count_songs, Formatters.count(music.songs)), style = RakType.rowTitle)
            Text(
                music.last?.let { stringResource(R.string.home_music_last, it.title) } ?: stringResource(R.string.home_music_unplayed),
                style = RakType.rowMeta, color = colors.inkMuted, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        val press = remember { MutableInteractionSource() }
        Box(
            Modifier.yields(press).size(48.dp).clip(RakShape.full).background(colors.primary).clickable(role = Role.Button, interactionSource = press, onClick = actions.shuffleAll),
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(R.drawable.ic_shuffle), stringResource(R.string.music_shuffle_all), tint = colors.onPrimary) }
    }
}
