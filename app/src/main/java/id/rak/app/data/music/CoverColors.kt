package id.rak.app.data.music

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Colours of the player for one cover, as ARGB (PRD §7.4). */
data class PlayerColors(val background: Int, val accent: Int, val onAccent: Int) {
    companion object {
        val Default = PlayerColors(0xFF0E4E52.toInt(), 0xFFF2B632.toInt(), 0xFF0A3336.toInt())
    }
}

/**
 * White text must always be readable, whatever is on the cover: the background is darkened until white reaches 7:1
 * on it, and the accent is lightened until it reaches 4.5:1 against that background.
 */
fun playerColorsOf(pixels: IntArray): PlayerColors {
    if (pixels.isEmpty()) return PlayerColors.Default
    // Similar pixels share a bucket of 4 bits per channel, so a photo has a few hundred candidates instead of thousands.
    val count = IntArray(BUCKETS)
    val red = LongArray(BUCKETS)
    val green = LongArray(BUCKETS)
    val blue = LongArray(BUCKETS)
    for (pixel in pixels) {
        if (pixel ushr 24 < 128) continue
        val r = pixel shr 16 and 0xFF
        val g = pixel shr 8 and 0xFF
        val b = pixel and 0xFF
        val bucket = (r shr 4 shl 8) or (g shr 4 shl 4) or (b shr 4)
        count[bucket]++
        red[bucket] += r
        green[bucket] += g
        blue[bucket] += b
    }
    var dominant: FloatArray? = null
    var most = 0f
    var vivid: FloatArray? = null
    var strongest = 0f
    val total = count.sum()
    for (bucket in 0 until BUCKETS) {
        val n = count[bucket]
        if (n == 0) continue
        val color = floatArrayOf(red[bucket].toFloat() / n, green[bucket].toFloat() / n, blue[bucket].toFloat() / n)
        val saturation = saturation(color)
        val value = maxOf(color[0], color[1], color[2]) / 255f
        // Black borders and white paper are common but say nothing about the cover.
        val weight = n * (0.15f + saturation)
        if (weight > most) { most = weight; dominant = color }
        val strength = saturation * value * min(1f, n / (total * 0.01f))
        if (strength > strongest) { strongest = strength; vivid = color }
    }
    if (dominant == null) return PlayerColors.Default
    val background = blend(dominant, BLACK) { luminance(it) <= DARK_ENOUGH }
    val floor = (luminance(background) + 0.05f) * ACCENT_CONTRAST - 0.05f
    val accent = blend(vivid ?: dominant, WHITE) { luminance(it) >= floor }
    // The icon on the accent: the background again, darker where that is not enough.
    val onAccent = blend(background, BLACK) { contrast(accent, it) >= ACCENT_CONTRAST }
    return PlayerColors(argb(background), argb(accent), argb(onAccent))
}

private const val BUCKETS = 4096
private const val ACCENT_CONTRAST = 4.6f // a little above the rule, so that rounding cannot break it
private const val DARK_ENOUGH = 1.05f / 7.1f - 0.05f
private val BLACK = floatArrayOf(0f, 0f, 0f)
private val WHITE = floatArrayOf(255f, 255f, 255f)

/** The first step from [color] towards [target] that is [good]. */
private inline fun blend(color: FloatArray, target: FloatArray, good: (FloatArray) -> Boolean): FloatArray {
    for (step in 0..50) {
        val t = step / 50f
        val mixed = FloatArray(3) { color[it] + (target[it] - color[it]) * t }
        if (good(mixed)) return mixed
    }
    return target
}

private fun saturation(color: FloatArray): Float {
    val high = max(color[0], max(color[1], color[2]))
    return if (high == 0f) 0f else (high - min(color[0], min(color[1], color[2]))) / high
}

private fun luminance(color: FloatArray): Float {
    fun channel(value: Float) = (value / 255f).let { if (it <= 0.04045f) it / 12.92f else ((it + 0.055f) / 1.055f).pow(2.4f) }
    return 0.2126f * channel(color[0]) + 0.7152f * channel(color[1]) + 0.0722f * channel(color[2])
}

private fun contrast(a: FloatArray, b: FloatArray): Float {
    val first = luminance(a) + 0.05f
    val second = luminance(b) + 0.05f
    return max(first, second) / min(first, second)
}

private fun argb(color: FloatArray): Int {
    fun channel(value: Float) = (value + 0.5f).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (channel(color[0]) shl 16) or (channel(color[1]) shl 8) or channel(color[2])
}
