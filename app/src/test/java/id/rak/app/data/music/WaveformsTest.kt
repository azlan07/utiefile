package id.rak.app.data.music

import id.rak.app.data.db.WaveformDao
import id.rak.app.data.db.WaveformEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformsTest {
    private val rows = mutableMapOf<String, WaveformEntity>()
    private val dao = object : WaveformDao {
        override suspend fun find(path: String) = rows[path]
        override suspend fun save(waveform: WaveformEntity) { rows[waveform.path] = waveform }
    }

    @Test
    fun `bars are 0,1 to 1 and follow the loudest moment`() {
        val bars = LoudnessBars(57_000_000)
        bars.add(0, 0.5f); bars.add(200_000, 0.1f)
        bars.add(30_500_000, 0.125f)
        bars.add(99_000_000, 0.02f) // some files claim to be shorter than they are
        val result = bars.result()
        assertEquals(57, result.size)
        assertEquals(1f, result[0], 0.001f)
        assertEquals(0.55f, result[30], 0.001f)
        assertEquals(0.1f, result[10], 0.001f)
        assertTrue(result[56] > 0.1f)
        assertTrue(LoudnessBars(1).result().all { it == 0.1f }) // silence
    }

    @Test
    fun `measured once per version of a file`() = runBlocking {
        var measured = 0
        val waveforms = Waveforms(dao) { measured++; FloatArray(WAVEFORM_BARS) { bar -> 0.1f + bar / 100f } }
        val first = waveforms.of("/a.mp3", 5)!!
        assertArrayEquals(first, waveforms.of("/a.mp3", 5)!!, 0.005f)
        assertEquals(1, measured)
        waveforms.of("/a.mp3", 6)
        assertEquals(2, measured)
        assertNull(Waveforms(dao) { null }.of("/rusak.mp3", 1))
        assertEquals(setOf("/a.mp3"), rows.keys)
    }
}
