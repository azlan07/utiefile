package id.rak.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import id.rak.app.core.FileKind

@Immutable
data class RakColors(
    val ground: Color, val surface: Color, val surfaceHigh: Color, val selected: Color,
    val ink: Color, val inkMuted: Color, val line: Color,
    val primary: Color, val onPrimary: Color,
    /** The front of a folder, and what shows behind it. */
    val folder: Color, val folderBack: Color,
    /** Text buttons on an [ink] bar. */
    val accentOnInk: Color,
    val spines: Map<FileKind, SpineColor>,
)

/** [on] is the text colour that stays readable on [fill]. */
@Immutable
data class SpineColor(val fill: Color, val on: Color)

/** Neutral on purpose: black stays black on every screen, without a tint. */
private val Ink = Color(0xFF0A0A0A)

val LightRak = RakColors(
    ground = Color(0xFFF3F6FB), surface = Color(0xFFFFFFFF), surfaceHigh = Color(0xFFE2E9F4),
    selected = Color(0xFFD3E4FF), ink = Ink, inkMuted = Color(0xFF4B5566), line = Color(0xFFCBD4E1),
    primary = Color(0xFF0F5AE8), onPrimary = Color(0xFFFFFFFF), folder = Color(0xFF5BA3FF), folderBack = Color(0xFF1E6FEB),
    accentOnInk = Color(0xFF8DBBFF),
    spines = mapOf(
        FileKind.Photo to SpineColor(Color(0xFFFFB930), Ink),
        FileKind.Video to SpineColor(Color(0xFFD9303E), Color.White),
        FileKind.App to SpineColor(Color(0xFF16235A), Color.White),
        FileKind.Audio to SpineColor(Color(0xFF0F5AE8), Color.White),
        FileKind.Other to SpineColor(Color(0xFFF7A9C1), Ink),
        FileKind.Document to SpineColor(Color(0xFFB5D3FF), Ink),
    ),
)

/** The ground is true black, so that OLED screens switch it off. */
val DarkRak = RakColors(
    ground = Color.Black, surface = Color(0xFF141517), surfaceHigh = Color(0xFF25272B),
    selected = Color(0xFF14315F), ink = Color(0xFFF4F6F9), inkMuted = Color(0xFFA9B0BB), line = Color(0xFF33363C),
    primary = Color(0xFF7DB1FF), onPrimary = Color(0xFF001A41), folder = Color(0xFF5B9DFF), folderBack = Color(0xFF2F67CC),
    accentOnInk = Color(0xFF0F55D6),
    spines = mapOf(
        FileKind.Photo to SpineColor(Color(0xFFFFC44D), Ink),
        FileKind.Video to SpineColor(Color(0xFFFF7070), Ink),
        FileKind.App to SpineColor(Color(0xFF4A5FC4), Color.White),
        FileKind.Audio to SpineColor(Color(0xFF7DB1FF), Ink),
        FileKind.Other to SpineColor(Color(0xFFFFB3CB), Ink),
        FileKind.Document to SpineColor(Color(0xFFC7DBF7), Ink),
    ),
)

val LocalRakColors = staticCompositionLocalOf { LightRak }
