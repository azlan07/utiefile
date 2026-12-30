package id.rak.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import id.rak.app.core.FileKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import id.rak.app.data.music.PlayerColors
import id.rak.app.ui.components.Artwork
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class ContrastTest {
    private val themes = mapOf("light" to LightRak, "dark" to DarkRak)

    private fun ratio(a: Color, b: Color): Float =
        (max(a.luminance(), b.luminance()) + 0.05f) / (min(a.luminance(), b.luminance()) + 0.05f)

    @Test
    fun `every text pair reaches 4_5 to 1`() {
        val failures = themes.flatMap { (name, c) ->
            val pairs = buildMap {
                for ((bg, color) in mapOf("ground" to c.ground, "surface" to c.surface, "surfaceHigh" to c.surfaceHigh, "selected" to c.selected)) {
                    put("ink on $bg", c.ink to color)
                }
                put("inkMuted on ground", c.inkMuted to c.ground)
                put("inkMuted on surface", c.inkMuted to c.surface)
                put("inkMuted on selected", c.inkMuted to c.selected)
                put("primary on ground", c.primary to c.ground)
                put("primary on surface", c.primary to c.surface)
                put("primary on surfaceHigh", c.primary to c.surfaceHigh)
                put("onPrimary on primary", c.onPrimary to c.primary)
                put("ground on ink", c.ground to c.ink)
                put("accentOnInk on ink", c.accentOnInk to c.ink)
                for ((kind, spine) in c.spines) put("spine $kind", spine.on to spine.fill)
            }
            pairs.filterValues { (a, b) -> ratio(a, b) < 4.5f }.map { "$name: ${it.key} = ${ratio(it.value.first, it.value.second)}" }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `every file kind has a spine colour in every theme`() {
        for (colors in themes.values) assertEquals(FileKind.entries.toSet(), colors.spines.keys)
    }

    @Test
    fun `black is black, without a tint`() {
        assertEquals(Color.Black, DarkRak.ground)
        for (color in listOf(LightRak.ink, DarkRak.ground)) assertTrue("$color", color.red == color.green && color.green == color.blue)
    }

    @Test // PRD §7.4
    fun `the player stays readable on every drawn cover`() {
        for (artwork in Artwork.all + null) {
            val colors = artwork?.colors ?: PlayerColors.Default
            assertTrue("white on $artwork", ratio(Color.White, Color(colors.background)) >= 7f)
            assertTrue("accent on $artwork", ratio(Color(colors.accent), Color(colors.background)) >= 4.5f)
            assertTrue("icon on $artwork", ratio(Color(colors.onAccent), Color(colors.accent)) >= 4.5f)
        }
    }
}
