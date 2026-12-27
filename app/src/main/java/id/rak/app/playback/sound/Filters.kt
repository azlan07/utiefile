package id.rak.app.playback.sound

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** One band as a second-order filter, after the "Audio EQ Cookbook" by Robert Bristow-Johnson. */
internal class Biquad(private val rate: Int, private val shape: Shape, private val hertz: Double) {
    enum class Shape { LowShelf, Peak, HighShelf }

    /** A band above what this sample rate can carry has nothing to change. */
    private val inaudible = hertz >= rate * 0.45
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0

    fun set(gain: Double) {
        if (inaudible || abs(gain) < 0.001) {
            b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
            return
        }
        val a = 10.0.pow(gain / 40)
        val w = 2 * PI * hertz / rate
        val c = cos(w)
        if (shape == Shape.Peak) {
            val alpha = sin(w) / (2 * PEAK_Q)
            fill(1 + alpha * a, -2 * c, 1 - alpha * a, 1 + alpha / a, -2 * c, 1 - alpha / a)
        } else {
            // The two shelves are mirror images of each other: the signs around the cosine change.
            val s = if (shape == Shape.LowShelf) 1 else -1
            val slope = 2 * sqrt(a) * sin(w) / sqrt(2.0)
            fill(
                a * ((a + 1) - s * (a - 1) * c + slope), s * 2 * a * ((a - 1) - s * (a + 1) * c), a * ((a + 1) - s * (a - 1) * c - slope),
                (a + 1) + s * (a - 1) * c + slope, -s * 2 * ((a - 1) + s * (a + 1) * c), (a + 1) + s * (a - 1) * c - slope,
            )
        }
    }

    private fun fill(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) {
        this.b0 = b0 / a0; this.b1 = b1 / a0; this.b2 = b2 / a0; this.a1 = a1 / a0; this.a2 = a2 / a0
    }

    /** [memory] holds two numbers for each channel, from [at] on. */
    fun next(x: Double, memory: DoubleArray, at: Int): Double {
        val y = b0 * x + memory[at]
        memory[at] = b1 * x - a1 * y + memory[at + 1]
        memory[at + 1] = b2 * x - a2 * y
        return y
    }

    /** How much louder a tone of [tone] hertz comes out, in decibels. */
    fun response(tone: Double): Double {
        val w = 2 * PI * tone / rate
        fun power(c0: Double, c1: Double, c2: Double): Double {
            val re = c0 + c1 * cos(w) + c2 * cos(2 * w)
            val im = c1 * sin(w) + c2 * sin(2 * w)
            return re * re + im * im
        }
        return 10 * log10(power(b0, b1, b2) / power(1.0, a1, a2))
    }

    private companion object {
        const val PEAK_Q = 0.8
    }
}

/** All bands one after another, for every channel of a stream. */
internal class FilterBank(rate: Int, channels: Int) {
    private val bands = SoundSettings.BANDS.mapIndexed { index, hertz ->
        when (index) {
            0 -> Biquad(rate, Biquad.Shape.LowShelf, hertz * 1.8)
            SoundSettings.BANDS.lastIndex -> Biquad(rate, Biquad.Shape.HighShelf, hertz / 1.8)
            else -> Biquad(rate, Biquad.Shape.Peak, hertz.toDouble())
        }
    }
    private val memory = DoubleArray(channels * bands.size * 2)
    private val tones = generateSequence(20.0) { it * TONE_STEP }.takeWhile { it < minOf(20_000.0, rate * 0.45) }.toList()

    fun set(gains: DoubleArray) = bands.forEachIndexed { index, band -> band.set(gains[index]) }

    /** Where the bands together lift the most, never below zero. That much has to come off first, or loud songs would crackle. */
    fun highest(): Double = (tones.maxOfOrNull(::response) ?: 0.0).let { if (it > 0.001) it + BETWEEN_TONES else 0.0 }

    fun response(tone: Double): Double = bands.sumOf { it.response(tone) }

    fun next(x: Double, channel: Int): Double {
        var y = x
        var at = channel * bands.size * 2
        for (band in bands) {
            y = band.next(y, memory, at)
            at += 2
        }
        return y
    }

    fun forget() = memory.fill(0.0)

    private companion object {
        val TONE_STEP = exp(ln(2.0) / 6)

        /** The highest place may lie between two of the tones that are looked at. */
        const val BETWEEN_TONES = 0.1
    }
}

internal fun ratioOf(decibels: Double) = 10.0.pow(decibels / 20)
