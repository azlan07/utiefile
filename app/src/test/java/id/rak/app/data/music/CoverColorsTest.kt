package id.rak.app.data.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

class CoverColorsTest {
    private fun luminance(argb: Int) = listOf(16 to 0.2126, 8 to 0.7152, 0 to 0.0722).sumOf { (shift, weight) ->
        val c = (argb shr shift and 0xFF) / 255.0
        weight * if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    private fun contrast(a: Int, b: Int) = (max(luminance(a), luminance(b)) + 0.05) / (min(luminance(a), luminance(b)) + 0.05)
    private val white = 0xFFFFFFFF.toInt()

    private fun check(colors: PlayerColors, name: String) {
        assertTrue("$name: white on background ${contrast(white, colors.background)}", contrast(white, colors.background) >= 7.0)
        assertTrue("$name: accent on background ${contrast(colors.accent, colors.background)}", contrast(colors.accent, colors.background) >= 4.5)
        assertTrue("$name: icon on accent ${contrast(colors.onAccent, colors.accent)}", contrast(colors.onAccent, colors.accent) >= 4.5)
    }

    @Test // TESTING 12
    fun `text stays readable on 200 random covers`() {
        val random = Random(4)
        repeat(200) { cover ->
            val palette = IntArray(random.nextInt(1, 7)) { 0xFF000000.toInt() or random.nextInt(0x1000000) }
            check(playerColorsOf(IntArray(64 * 64) { palette[random.nextInt(palette.size)] }), "cover $cover")
        }
    }

    @Test
    fun `extremes work too`() {
        for (color in listOf(0xFFFFFFFF, 0xFF000000, 0xFFFFFF00, 0xFF808080, 0xFFFF0000, 0xFF0000FF)) check(playerColorsOf(IntArray(4096) { color.toInt() }), color.toString(16))
        check(PlayerColors.Default, "default")
        assertEquals(PlayerColors.Default, playerColorsOf(IntArray(0)))
        assertEquals(PlayerColors.Default, playerColorsOf(IntArray(64))) // fully transparent
    }

    @Test
    fun `the picture decides, not its white border`() {
        val blue = 0xFF24336B.toInt()
        val yellow = 0xFFF6C95B.toInt()
        val colors = playerColorsOf(IntArray(1000) { if (it < 450) white else if (it < 850) blue else yellow })
        assertEquals("mostly blue", colors.background and 0xFF, listOf(16, 8, 0).maxOf { colors.background shr it and 0xFF })
        assertTrue("warm accent", (colors.accent shr 16 and 0xFF) > (colors.accent and 0xFF))
    }
}
