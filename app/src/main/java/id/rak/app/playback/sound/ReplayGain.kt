package id.rak.app.playback.sound

import androidx.annotation.OptIn
import androidx.media3.common.Metadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.extractor.metadata.id3.InternalFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import kotlin.math.log10

/** How much louder or softer a song wants to be played, from the tags that music programs leave behind. */
@OptIn(UnstableApi::class)
internal object ReplayGain {
    /** Zero without tags. Never so much that the loudest place of the song would be cut off. */
    fun of(metadata: Metadata?): Double {
        val tags = metadata?.let(::tagsOf).orEmpty()
        val r128 = tags["R128_TRACK_GAIN"] ?: tags["R128_ALBUM_GAIN"]
        val (gain, peak) = when {
            tags["REPLAYGAIN_TRACK_GAIN"].number() != null -> tags["REPLAYGAIN_TRACK_GAIN"].number() to tags["REPLAYGAIN_TRACK_PEAK"].number()
            tags["REPLAYGAIN_ALBUM_GAIN"].number() != null -> tags["REPLAYGAIN_ALBUM_GAIN"].number() to tags["REPLAYGAIN_ALBUM_PEAK"].number()
            // Opus counts in 256ths and aims 5 dB lower than ReplayGain (RFC 7845, 5.2.1).
            else -> r128?.trim()?.toIntOrNull()?.let { it / 256.0 + 5 } to null
        }
        val limit = if (peak != null && peak > 0) -20 * log10(peak) else 0.0
        return (gain ?: 0.0).coerceIn(-MAX, MAX).coerceAtMost(maxOf(0.0, limit))
    }

    private fun tagsOf(metadata: Metadata): Map<String, String> = (0 until metadata.length()).mapNotNull { index ->
        when (val entry = metadata[index]) {
            is TextInformationFrame -> entry.description?.let { it to entry.values.firstOrNull().orEmpty() }
            is InternalFrame -> entry.description to entry.text
            is VorbisComment -> entry.key to entry.value
            else -> null
        }
    }.associate { (key, value) -> key.uppercase() to value }

    private val NUMBER = Regex("""[-+]?\d+([.,]\d+)?""")

    private fun String?.number(): Double? = this?.let { NUMBER.find(it)?.value?.replace(',', '.')?.toDoubleOrNull() }

    private const val MAX = 18.0
}

/** Tells [processor] about each song just before its first sample arrives, also when one follows another without a gap. */
@OptIn(UnstableApi::class)
internal class SoundSink(sink: AudioSink, private val processor: SoundProcessor) : ForwardingAudioSink(sink) {
    override fun configure(config: AudioSink.AudioSinkConfig) {
        processor.songGain = ReplayGain.of(config.format.metadata)
        super.configure(config)
    }
}
