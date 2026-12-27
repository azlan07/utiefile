package id.rak.app.playback.sound

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Equalizer and even volume. Rak computes both itself instead of using the phone's own effects, because those differ
 * from maker to maker (ADR-043). Everything but [settings] and [songGain] belongs to the playback thread.
 */
@OptIn(UnstableApi::class)
class SoundProcessor : BaseAudioProcessor() {
    /** May change at any time, also in the middle of a song. */
    @Volatile var settings = SoundSettings()

    /** What the tags of the coming song say, in decibels. Counts from the next stream on, see [onFlush]. */
    @Volatile var songGain = 0.0

    private var bank: FilterBank? = null
    private var channels = 0
    private val gains = DoubleArray(SoundSettings.BANDS.size)
    private var volume = 1.0
    private var room = 0.0
    private var thisSong = 0.0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET

    override fun onFlush(metadata: AudioProcessor.StreamMetadata) {
        channels = inputAudioFormat.channelCount
        thisSong = songGain
        bank = FilterBank(inputAudioFormat.sampleRate, channels)
        // A new song starts with its own volume, it does not slide into it.
        moveBands(settings, all = true)
        volume = wanted(settings)
    }

    override fun onReset() {
        bank = null
    }

    override fun queueInput(input: ByteBuffer) {
        val size = input.remaining()
        if (size == 0) return
        val output = replaceOutputBuffer(size)
        val bank = bank
        val frame = channels * 2
        while (bank != null && input.remaining() >= frame) {
            val settings = settings
            val moving = moveBands(settings, all = false)
            val wanted = wanted(settings)
            val frames = minOf(BLOCK, input.remaining() / frame)
            if (!moving && gains.all { it == 0.0 } && volume == 1.0 && wanted == 1.0) {
                val end = input.limit()
                input.limit(input.position() + frames * frame)
                output.put(input)
                input.limit(end)
                bank.forget()
                continue
            }
            val step = (wanted - volume) / BLOCK
            for (i in 0 until frames) {
                volume += step
                for (channel in 0 until channels) {
                    val y = bank.next(input.short * volume, channel)
                    output.putShort(y.roundToInt().coerceIn(-32_768, 32_767).toShort())
                }
            }
            if (abs(wanted - volume) < 1e-6 || frames == BLOCK) volume = wanted
        }
        output.put(input) // half a frame would be a broken file, but must not get stuck
        output.flip()
    }

    private fun wanted(settings: SoundSettings) = ratioOf((if (settings.even) thisSong else 0.0) - room)

    /** Glides, because a jump in a filter can be heard as a click. True while anything moved. */
    private fun moveBands(settings: SoundSettings, all: Boolean): Boolean {
        var moved = all
        for (band in gains.indices) {
            val target = if (settings.equalizer) settings.gains[band].toDouble() else 0.0
            val way = target - gains[band]
            if (way == 0.0 && !all) continue
            gains[band] = if (all || abs(way) < 0.05) target else gains[band] + way * 0.2
            moved = true
        }
        if (moved) bank?.let {
            it.set(gains)
            room = it.highest()
        }
        return moved
    }

    private companion object {
        /** Frames between two looks at the settings, six thousandths of a second. */
        const val BLOCK = 256
    }
}
