package id.rak.app.ui.sound

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.playback.sound.Preset
import id.rak.app.playback.sound.SoundSettings
import id.rak.app.playback.sound.SoundSettings.Companion.MAX_GAIN
import id.rak.app.ui.components.Block
import id.rak.app.ui.components.RakSheet
import id.rak.app.ui.components.SegmentRow
import id.rak.app.ui.components.latest
import id.rak.app.ui.settings.SettingsPage
import id.rak.app.ui.settings.SwitchRow
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakMotion
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType
import kotlin.math.roundToInt

/** From the settings. */
@Composable
fun SoundScreen(sound: SoundSettings?, onChange: (SoundSettings) -> Unit, onBack: () -> Unit) =
    SettingsPage(stringResource(R.string.sound_title), onBack) { if (sound != null) SoundPanel(sound, onChange) }

/** Over the player, so that every change can be heard at once. */
@Composable
fun SoundSheet(sound: SoundSettings, onChange: (SoundSettings) -> Unit, onDismiss: () -> Unit) =
    RakSheet(stringResource(R.string.sound_title), onDismiss, closeLabel = stringResource(R.string.action_close)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) { SoundPanel(sound, onChange) }
    }

@Composable
private fun ColumnScope.SoundPanel(sound: SoundSettings, onChange: (SoundSettings) -> Unit) {
    Block(Modifier.padding(top = 12.dp)) { SwitchRow(stringResource(R.string.sound_equalizer), stringResource(R.string.sound_equalizer_body), sound.equalizer) { onChange(sound.copy(equalizer = it)) } }
    Board(sound, onChange)
    Text(stringResource(R.string.sound_hint), Modifier.padding(horizontal = RakSpace.edge).padding(top = 12.dp), style = RakType.rowMeta, color = LocalRakColors.current.inkMuted)
    SegmentRow(
        Preset.entries.map { stringResource(it.label) }, sound.preset?.ordinal ?: -1,
        onSelect = { onChange(sound.copy(equalizer = true, gains = Preset.entries[it].gains)) }, Modifier.padding(horizontal = RakSpace.edge, vertical = 16.dp),
    )
    Block { SwitchRow(stringResource(R.string.sound_even), stringResource(R.string.sound_even_body), sound.even) { onChange(sound.copy(even = it)) } }
}

internal val Preset.label get() = when (this) {
    Preset.Flat -> R.string.sound_flat
    Preset.Bass -> R.string.sound_bass
    Preset.Vocal -> R.string.sound_vocal
    Preset.Treble -> R.string.sound_treble
    Preset.Rock -> R.string.sound_rock
    Preset.Acoustic -> R.string.sound_acoustic
}

/** Five spines on a board, like the shelf on the home screen: the taller, the louder. */
@Composable
private fun Board(sound: SoundSettings, onChange: (SoundSettings) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = RakSpace.edge, end = RakSpace.edge, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SoundSettings.BANDS.forEachIndexed { band, hertz ->
            Band(hertz, sound.gains[band], sound.equalizer, onChange = { onChange(sound.with(band, it)) }, Modifier.weight(1f).testTag("band-$band"))
        }
    }
}

@Composable
private fun Band(hertz: Int, gain: Int, on: Boolean, onChange: (Int) -> Unit, modifier: Modifier) {
    val colors = LocalRakColors.current
    val haptics = LocalHapticFeedback.current
    // One tick for every step the finger passes, like a real slider with notches.
    val change = latest<Int> { if (it != gain) { haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick); onChange(it) } }
    val height by animateFloatAsState((gain + MAX_GAIN) / (2f * MAX_GAIN), RakMotion.select(), label = "band")
    val fill by animateColorAsState(if (on) colors.primary else colors.inkMuted.copy(alpha = 0.55f), RakMotion.fade(), label = "bandFill")
    val name = stringResource(R.string.sound_band, Formatters.count(hertz))
    val spoken = stringResource(R.string.sound_gain, signed(gain))
    Column(
        modifier.semantics {
            contentDescription = name
            stateDescription = spoken
            progressBarRangeInfo = ProgressBarRangeInfo(gain.toFloat(), -MAX_GAIN.toFloat()..MAX_GAIN.toFloat(), 2 * MAX_GAIN - 1)
            setProgress { change(it.roundToInt().coerceIn(-MAX_GAIN, MAX_GAIN)); true }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(signed(gain), Modifier.clearAndSetSemantics { }, style = RakType.spineMeta, color = if (on) colors.ink else colors.inkMuted)
        val line = colors.inkMuted.copy(alpha = 0.5f)
        Box(
            Modifier
                .padding(vertical = 6.dp)
                .fillMaxWidth()
                .height(168.dp)
                .clip(RakShape.spine)
                .background(colors.surfaceHigh)
                .pointerInput(Unit) {
                    fun at(y: Float) = ((1f - y / size.height) * 2 * MAX_GAIN - MAX_GAIN).roundToInt().coerceIn(-MAX_GAIN, MAX_GAIN)
                    detectTapGestures { change(at(it.y)) }
                }
                .pointerInput(Unit) {
                    fun at(y: Float) = ((1f - y / size.height) * 2 * MAX_GAIN - MAX_GAIN).roundToInt().coerceIn(-MAX_GAIN, MAX_GAIN)
                    detectVerticalDragGestures { pointer, _ -> pointer.consume(); change(at(pointer.position.y)) }
                }
                .drawBehind {
                    // Never quite gone, so that there is always something to take hold of.
                    val top = size.height * (1f - height.coerceIn(0.03f, 1f))
                    drawRoundRect(fill, Offset(0f, top), Size(size.width, size.height - top + 4.dp.toPx()), CornerRadius(4.dp.toPx()))
                    drawLine(line, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.dp.toPx())
                },
        )
        Text(if (hertz < 1_000) "$hertz" else "${Formatters.count(hertz / 1_000)}${if (hertz % 1_000 == 0) "" else ",${hertz % 1_000 / 100}"}k", Modifier.clearAndSetSemantics { }, style = RakType.spineMeta, color = colors.inkMuted, textAlign = TextAlign.Center)
    }
}

private fun signed(gain: Int) = if (gain > 0) "+$gain" else if (gain < 0) "−${-gain}" else "0"
