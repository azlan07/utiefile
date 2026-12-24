package id.rak.app.ui.components

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class WaveformBarsTest {
    @Test
    fun `keeps the peak of each group so loud moments stay visible`() {
        assertArrayEquals(floatArrayOf(0.9f, 0.4f), waveformBars(floatArrayOf(0.1f, 0.9f, 0.4f, 0.2f), 2), 0f)
    }

    @Test
    fun `stretches a short recording to the requested count`() {
        assertArrayEquals(floatArrayOf(0.2f, 0.2f, 0.8f, 0.8f), waveformBars(floatArrayOf(0.2f, 0.8f), 4), 0f)
    }

    @Test
    fun `a song that is not analysed yet is a flat line`() {
        assertArrayEquals(FloatArray(5), waveformBars(FloatArray(0), 5), 0f)
    }

    @Test
    fun `returns exactly the requested number of bars for any input length`() {
        for (n in 1..200) assertEquals(57, waveformBars(FloatArray(n) { 0.5f }, 57).size)
    }
}
