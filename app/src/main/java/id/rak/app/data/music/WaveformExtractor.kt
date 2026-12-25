package id.rak.app.data.music

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import id.rak.app.data.db.WaveformDao
import id.rak.app.data.db.WaveformEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

const val WAVEFORM_BARS = 57

/** Collects loudness per bar while the samples come in. */
internal class LoudnessBars(private val durationUs: Long) {
    private val peaks = FloatArray(WAVEFORM_BARS)

    fun barAt(timeUs: Long): Int = (timeUs * WAVEFORM_BARS / durationUs).toInt().coerceIn(0, WAVEFORM_BARS - 1)
    fun startOf(bar: Int): Long = durationUs * bar / WAVEFORM_BARS

    /** [rms] is the loudness of a short stretch of sound, 0 to 1. The loudest stretch of a bar counts. */
    fun add(timeUs: Long, rms: Float) {
        val bar = barAt(timeUs)
        if (rms > peaks[bar]) peaks[bar] = rms
    }

    /** 0.1 to 1. The square root brings quiet parts closer to how loud they feel. */
    fun result(): FloatArray {
        val loudest = peaks.max()
        if (loudest <= 0f) return FloatArray(WAVEFORM_BARS) { 0.1f }
        return FloatArray(WAVEFORM_BARS) { 0.1f + 0.9f * sqrt(peaks[it] / loudest) }
    }
}

/** Loudness bars of a song: from the database if they are there, otherwise measured once. One song at a time. */
class Waveforms(private val dao: WaveformDao, private val measure: suspend (path: String) -> FloatArray? = ::measureLoudness) {
    private val lock = Mutex()

    /** Null when the file cannot be decoded. Cancelling stops the measuring. */
    suspend fun of(path: String, modifiedAt: Long): FloatArray? {
        stored(path, modifiedAt)?.let { return it }
        return lock.withLock {
            stored(path, modifiedAt) ?: measure(path)?.also { bars ->
                dao.save(WaveformEntity(path, modifiedAt, ByteArray(bars.size) { (bars[it] * 255).toInt().toByte() }))
            }
        }
    }

    private suspend fun stored(path: String, modifiedAt: Long) =
        dao.find(path)?.takeIf { it.modifiedAt == modifiedAt && it.buckets.size == WAVEFORM_BARS }?.buckets?.let { bytes -> FloatArray(bytes.size) { (bytes[it].toInt() and 0xFF) / 255f } }
}

/**
 * Decodes a short piece of every bar instead of the whole song: the picture looks the same, and an hour-long
 * recording takes as little battery as a song of three minutes.
 */
private suspend fun measureLoudness(path: String): FloatArray? = withContext(Dispatchers.Default) {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(path)
        val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return@withContext null
        val format = extractor.getTrackFormat(track)
        val duration = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0
        if (duration <= 0) return@withContext null
        extractor.selectTrack(track)
        codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!).apply { configure(format, null, null, 0); start() }
        decodeInto(LoudnessBars(duration), extractor, codec)
    } catch (_: IOException) {
        null
    } catch (_: IllegalStateException) { // MediaCodec.CodecException is one of these
        null
    } catch (_: IllegalArgumentException) {
        null
    } finally {
        codec?.release()
        extractor.release()
    }
}

private suspend fun decodeInto(bars: LoudnessBars, extractor: MediaExtractor, codec: MediaCodec): FloatArray? {
    val info = MediaCodec.BufferInfo()
    var bar = 0
    var fed = false
    var encoding = AudioFormat.ENCODING_PCM_16BIT
    var idle = 0
    while (true) {
        currentCoroutineContext().ensureActive()
        if (!fed) {
            val slot = codec.dequeueInputBuffer(WAIT_US)
            if (slot >= 0) {
                val size = extractor.readSampleData(codec.getInputBuffer(slot)!!, 0)
                val time = extractor.sampleTime
                if (size < 0 || time < 0) {
                    codec.queueInputBuffer(slot, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    fed = true
                } else {
                    codec.queueInputBuffer(slot, 0, size, time, 0)
                    extractor.advance()
                    // Enough of this bar? On to the next one. A file that cannot jump is simply read through.
                    val next = maxOf(bar, bars.barAt(time)) + 1
                    if (time > bars.startOf(next - 1) + PIECE_US && next < WAVEFORM_BARS && extractor.sampleTime in 0 until bars.startOf(next)) {
                        extractor.seekTo(bars.startOf(next), MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                        bar = next
                    }
                }
            }
        }
        val out = codec.dequeueOutputBuffer(info, WAIT_US)
        when {
            out >= 0 -> {
                idle = 0
                codec.getOutputBuffer(out)?.let { if (info.size > 0) bars.add(info.presentationTimeUs, loudness(it, info, encoding)) }
                codec.releaseOutputBuffer(out, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return bars.result()
            }
            out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED ->
                if (codec.outputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) encoding = codec.outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
            fed && ++idle > MAX_IDLE -> return bars.result() // some decoders forget to say that they are done
        }
    }
}

private fun loudness(buffer: ByteBuffer, info: MediaCodec.BufferInfo, encoding: Int): Float {
    buffer.position(info.offset).limit(info.offset + info.size)
    val samples = buffer.slice().order(ByteOrder.nativeOrder())
    return if (encoding == AudioFormat.ENCODING_PCM_FLOAT) samples.asFloatBuffer().let { floats -> rms(floats.remaining()) { floats.get(it) } }
    else samples.asShortBuffer().let { shorts -> rms(shorts.remaining()) { shorts.get(it) / 32768f } }
}

/** Every fourth sample is plenty for a bar of a few millimetres. */
private inline fun rms(size: Int, sample: (Int) -> Float): Float {
    var sum = 0.0
    var count = 0
    for (i in 0 until size step 4) {
        val value = sample(i)
        sum += value * value
        count++
    }
    return if (count == 0) 0f else sqrt(sum / count).toFloat()
}

private const val WAIT_US = 5_000L
private const val PIECE_US = 250_000L
private const val MAX_IDLE = 200
