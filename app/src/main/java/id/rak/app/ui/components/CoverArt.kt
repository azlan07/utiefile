package id.rak.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import id.rak.app.data.music.Cover
import id.rak.app.data.music.NoPicture
import id.rak.app.data.music.PlayerColors
import id.rak.app.ui.theme.LocalRakColors
import kotlin.math.hypot

/** Colours that go together, both as a picture and for the player around it. */
private class Palette(background: Long, accent: Long, onAccent: Long, mid: Long, soft: Long, light: Long) {
    val player = PlayerColors(background.toInt(), accent.toInt(), onAccent.toInt())
    val background = Color(background)
    val accent = Color(accent)
    val mid = Color(mid)
    val soft = Color(soft)
    val light = Color(light)
}

private val palettes = listOf(
    Palette(0xFF24336B, 0xFFF6C95B, 0xFF1B2450, 0xFFB23A35, 0xFFD9532F, 0xFFFBE7B8),
    Palette(0xFF0F4C81, 0xFFCFE6FF, 0xFF06294A, 0xFF1F7AC4, 0xFF6DB7F0, 0xFFEAF4FF),
    Palette(0xFF0C3E9C, 0xFFFFB930, 0xFF061F52, 0xFFF7A9C1, 0xFFFFB930, 0xFFFFE7B0),
    Palette(0xFF7B2D43, 0xFFF3C3CF, 0xFF4A1727, 0xFFE7A9B8, 0xFFC96A80, 0xFFF3D9DF),
    Palette(0xFF4A2C82, 0xFFE3D1FF, 0xFF2A1650, 0xFF7B54C9, 0xFFB394EE, 0xFFEFE6FF),
)

private val patterns = listOf(DrawScope::sunset, DrawScope::waves, DrawScope::stripes, DrawScope::arches, DrawScope::fields)

/** A drawn cover for music that brings none: one of 25, and always the same one for the same album. */
@Immutable
data class Artwork(private val pattern: Int, private val palette: Int) {
    val colors: PlayerColors get() = palettes[palette].player

    internal fun draw(scope: DrawScope) = patterns[pattern](scope, palettes[palette])

    companion object {
        val all = palettes.indices.flatMap { palette -> patterns.indices.map { Artwork(it, palette) } }

        fun of(name: String): Artwork = all[Math.floorMod(name.hashCode(), all.size)]
    }
}

/** A cover, or its drawn stand-in. [artwork] is only drawn once it is certain that there is no picture, so nothing flashes. */
@Composable
fun CoverArt(cover: Cover?, artwork: Artwork, modifier: Modifier = Modifier) {
    var missing by remember(cover) { mutableStateOf(cover == null || NoPicture.isKnown(cover)) }
    Box(modifier.background(LocalRakColors.current.surfaceHigh)) {
        if (missing) {
            ArtworkCanvas(artwork, Modifier.fillMaxSize())
        } else {
            val context = LocalContext.current
            val request = remember(cover) { ImageRequest.Builder(context).data(cover).crossfade(true).build() }
            AsyncImage(
                request, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                onState = { if (it is AsyncImagePainter.State.Error) missing = true },
            )
        }
    }
}

@Composable
fun ArtworkCanvas(artwork: Artwork, modifier: Modifier) = Canvas(modifier) { clipRect { artwork.draw(this) } }

private fun DrawScope.sunset(colors: Palette) {
    drawRect(colors.background)
    drawRect(colors.mid, Offset(0f, size.height * 0.74f), Size(size.width, size.height * 0.26f))
    drawRect(colors.soft, Offset(0f, size.height * 0.87f), Size(size.width, size.height * 0.14f))
    drawCircle(colors.accent, size.minDimension * 0.17f, Offset(size.width * 0.66f, size.height * 0.34f))
}

private fun DrawScope.waves(colors: Palette) {
    val far = hypot(size.width, size.height)
    for (ring in 11 downTo 0) drawCircle(if (ring % 2 == 0) colors.light else colors.mid, far * 0.09f * (ring + 1), Offset(0f, size.height))
}

private fun DrawScope.stripes(colors: Palette) {
    drawRect(colors.background)
    for (group in 0..3) {
        val x = size.width * group * 0.25f
        drawRect(colors.soft, Offset(x + size.width * 0.12f, 0f), Size(size.width * 0.04f, size.height))
        drawRect(colors.mid, Offset(x + size.width * 0.16f, 0f), Size(size.width * 0.09f + 1f, size.height))
    }
}

private fun DrawScope.arches(colors: Palette) {
    drawRect(colors.light)
    val middle = Offset(size.width / 2, size.height)
    drawCircle(colors.background, size.minDimension * 0.6f, middle)
    drawCircle(colors.mid, size.minDimension * 0.38f, middle)
}

private fun DrawScope.fields(colors: Palette) {
    drawRect(colors.light)
    val middle = Offset(size.width / 2, size.height / 2)
    val box = Rect(Offset.Zero, size)
    for ((a, b) in listOf(box.topLeft to box.topRight, box.bottomLeft to box.bottomRight)) {
        drawPath(Path().apply { moveTo(middle.x, middle.y); lineTo(a.x, a.y); lineTo(b.x, b.y); close() }, colors.mid)
    }
}

/** The least width of an album in a grid: two in a row on a phone of 360 dp. */
val AlbumWidth = 140.dp
