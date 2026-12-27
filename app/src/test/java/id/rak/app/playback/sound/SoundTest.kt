package id.rak.app.playback.sound

import androidx.media3.common.C
import androidx.media3.common.Metadata
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.extractor.metadata.id3.InternalFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SoundTest {
    private val rate = 44_100

    private fun processor(settings: SoundSettings, songGain: Double = 0.0, channels: Int = 1, rate: Int = this.rate) = SoundProcessor().also {
        it.settings = settings
        it.songGain = songGain
        it.configure(AudioProcessor.AudioFormat(rate, channels, C.ENCODING_PCM_16BIT))
        it.flush(AudioProcessor.StreamMetadata.DEFAULT)
    }

    private fun tone(hertz: Double, level: Double = 0.25, seconds: Double = 1.0, rate: Int = this.rate) = ShortArray((rate * seconds).toInt()) { (sin(2 * PI * hertz * it / rate) * level * 32_767).toInt().toShort() }

    private fun SoundProcessor.play(samples: ShortArray): ShortArray {
        val out = ShortArray(samples.size)
        var at = 0
        // Odd portions, as decoders hand them out.
        for (part in samples.toList().chunked(1_152 * 2)) {
            val input = ByteBuffer.allocateDirect(part.size * 2).order(ByteOrder.nativeOrder())
            part.forEach(input::putShort)
            input.flip()
            queueInput(input)
            assertEquals(0, input.remaining())
            output.asShortBuffer().let { it.get(out, at, it.remaining().also { count -> at += count }) }
        }
        assertEquals(samples.size, at)
        return out
    }

    private fun ShortArray.level(from: Int = size / 2) = 20 * log10(sqrt(drop(from).sumOf { it.toDouble() * it } / (size - from)))
    private fun lift(settings: SoundSettings, hertz: Double) = tone(hertz).let { processor(settings).play(it).level() - it.level() }

    @Test // AC-21-1
    fun `a raised band lifts its tones and leaves the others`() {
        val bass = SoundSettings(true, listOf(6, 0, 0, 0, 0))
        assertEquals(6.0, lift(bass, 60.0) - lift(bass, 3_600.0), 1.0)
        val treble = SoundSettings(true, listOf(0, 0, 0, 0, -8))
        assertEquals(-8.0, lift(treble, 14_000.0) - lift(treble, 230.0), 1.0)
        val middle = SoundSettings(true, listOf(0, 0, 10, 0, 0))
        assertEquals(10.0, lift(middle, 910.0) - lift(middle, 40.0), 1.0)
    }

    @Test // AC-21-1
    fun `the loudest tone stays whole at every setting`() {
        for (settings in Preset.entries.map { SoundSettings(true, it.gains) } + SoundSettings(true, List(5) { 12 })) for (hertz in listOf(50.0, 140.0, 910.0, 7_000.0)) {
            val out = processor(settings).play(tone(hertz, level = 1.0))
            val clipped = out.drop(out.size / 2).count { abs(it.toInt()) >= 32_767 }
            assertEquals("$settings at $hertz", 0, clipped)
        }
    }

    @Test // AC-21-2
    fun `without a wish every bit stays as it was`() {
        val noise = java.util.Random(7).let { random -> ShortArray(10_000) { random.nextInt(65_536).toShort() } }
        assertArrayEquals(noise, processor(SoundSettings(), songGain = -6.0, channels = 2).play(noise))
        assertArrayEquals("bands of a switched off equalizer", noise, processor(SoundSettings(false, listOf(12, 0, 0, 0, 0))).play(noise))
    }

    @Test // AC-21-3
    fun `a song with a tag has its volume from the first sample on`() {
        val song = tone(1_000.0)
        val out = processor(SoundSettings(even = true), songGain = -6.0).play(song)
        assertEquals(-6.0, out.level(0) - song.level(0), 0.05)
        for (i in 10..20) assertEquals(song[i] * 10.0.pow(-0.3), out[i].toDouble(), 2.0)
    }

    @Test
    fun `the next song brings its own volume, not a moment earlier`() {
        val processor = processor(SoundSettings(even = true), songGain = -6.0)
        val song = tone(1_000.0)
        processor.songGain = 0.0 // the next one is announced while this one still plays
        assertEquals(-6.0, processor.play(song).level(0) - song.level(0), 0.05)
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        assertArrayEquals(song, processor.play(song))
    }

    @Test
    fun `moving a band while music plays makes no click`() {
        val song = tone(200.0)
        val processor = processor(SoundSettings(true))
        val before = processor.play(song)
        processor.settings = SoundSettings(true, listOf(12, 12, 0, 0, 0))
        val after = processor.play(song.copyOfRange(0, song.size / 2 * 2))
        val steepest = (1 until song.size).maxOf { abs(song[it] - song[it - 1]) }
        val whole = before + after
        val jump = (before.size - 5 until whole.size).maxOf { abs(whole[it] - whole[it - 1]) }
        assertTrue("$jump against $steepest", jump <= steepest * 1.3)
    }

    @Test
    fun `channels do not leak into each other, and low sample rates work`() {
        val left = tone(100.0)
        val both = ShortArray(left.size * 2) { if (it % 2 == 0) left[it / 2] else 0 }
        val out = processor(SoundSettings(true, Preset.Bass.gains), channels = 2).play(both)
        assertTrue(out.filterIndexed { i, _ -> i % 2 == 1 }.all { it.toInt() == 0 })
        val phone = processor(SoundSettings(true, List(5) { 6 }), rate = 8_000).play(tone(300.0, rate = 8_000))
        assertTrue(phone.level() > 0)
    }

    private fun gain(vararg tags: Pair<String, String>) = ReplayGain.of(Metadata(tags.map { VorbisComment(it.first, it.second) }))

    @Test // AC-21-3
    fun `tags are read from every kind of file`() {
        assertEquals(-6.54, gain("replaygain_track_gain" to "-6.54 dB"), 0.001)
        assertEquals("album only", -3.0, gain("REPLAYGAIN_ALBUM_GAIN" to "-3,00 dB"), 0.001)
        assertEquals("the song's own tag wins", -1.0, gain("REPLAYGAIN_ALBUM_GAIN" to "-3 dB", "REPLAYGAIN_TRACK_GAIN" to "-1 dB"), 0.001)
        assertEquals("Opus", -5.0, gain("R128_TRACK_GAIN" to "-2560"), 0.001)
        assertEquals("MP3", -7.1, ReplayGain.of(Metadata(TextInformationFrame("TXXX", "REPLAYGAIN_TRACK_GAIN", listOf("-7.10 dB")))), 0.001)
        assertEquals("M4A", -2.2, ReplayGain.of(Metadata(InternalFrame("com.apple.iTunes", "replaygain_track_gain", "-2.20 dB"))), 0.001)
        assertEquals(0.0, ReplayGain.of(null), 0.0)
        assertEquals("nonsense", 0.0, gain("REPLAYGAIN_TRACK_GAIN" to "loud"), 0.0)
    }

    @Test // AC-21-3
    fun `a quiet song is never lifted over its own peak`() {
        assertEquals(3.0, gain("REPLAYGAIN_TRACK_GAIN" to "+3 dB", "REPLAYGAIN_TRACK_PEAK" to "0.5"), 0.001)
        assertEquals(20 * log10(1 / 0.9), gain("REPLAYGAIN_TRACK_GAIN" to "+9 dB", "REPLAYGAIN_TRACK_PEAK" to "0.9"), 0.001)
        assertEquals("peak unknown", 0.0, gain("REPLAYGAIN_TRACK_GAIN" to "+9 dB"), 0.0)
        assertEquals("the peak never softens", -2.0, gain("REPLAYGAIN_TRACK_GAIN" to "-2 dB", "REPLAYGAIN_TRACK_PEAK" to "1.2"), 0.001)
    }

    @Test
    fun `bands moved by hand are no preset any more`() {
        assertEquals(Preset.Bass, SoundSettings(true, Preset.Bass.gains).preset)
        val moved = SoundSettings(false, Preset.Bass.gains).with(2, 40)
        assertNull(moved.preset)
        assertEquals(listOf(6, 4, 12, 0, 1), moved.gains)
        assertTrue("whoever moves a band wants to hear it", moved.equalizer)
        assertEquals(Preset.Flat.gains, SoundSettings.read("1,2"))
        assertEquals(listOf(1, -12, 0, 0, 12), SoundSettings.read("1,-90,0,0,12"))
    }
}
