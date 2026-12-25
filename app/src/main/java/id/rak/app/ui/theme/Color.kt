package id.rak.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import id.rak.app.core.FileKind

@Immutable
data class RakColors(
    val ground: Color, val surface: Color, val surfaceHigh: Color, val selected: Color,
    val ink: Color, val inkMuted: Color, val line: Color,
    val primary: Color, val onPrimary: Color, val folder: Color,
    /** Text buttons on an [ink] bar. */
    val accentOnInk: Color,
    val spines: Map<FileKind, SpineColor>,
)

/** [on] is the text colour that stays readable on [fill]. */
@Immutable
data class SpineColor(val fill: Color, val on: Color)

private val Ink = Color(0xFF122025)
private val InkDark = Color(0xFF102022)

val LightRak = RakColors(
    ground = Color(0xFFF1F4F5), surface = Color(0xFFFFFFFF), surfaceHigh = Color(0xFFDFE7E9),
    selected = Color(0xFFCFE5E5), ink = Ink, inkMuted = Color(0xFF4A5C63), line = Color(0xFFC8D3D6),
    primary = Color(0xFF0A5F63), onPrimary = Color(0xFFFFFFFF), folder = Color(0xFFA9BDC2),
    accentOnInk = Color(0xFF86D3D1),
    spines = mapOf(
        FileKind.Photo to SpineColor(Color(0xFFF2B632), Ink),
        FileKind.Video to SpineColor(Color(0xFFBE3B21), Color.White),
        FileKind.App to SpineColor(Color(0xFF2B3A67), Color.White),
        FileKind.Audio to SpineColor(Color(0xFF0A5F63), Color.White),
        FileKind.Other to SpineColor(Color(0xFFE7A9B8), Ink),
        FileKind.Document to SpineColor(Color(0xFFBCD0D6), Ink),
    ),
)

val DarkRak = RakColors(
    ground = Color(0xFF0F1D20), surface = Color(0xFF192B2F), surfaceHigh = Color(0xFF243A3F),
    selected = Color(0xFF1F4649), ink = Color(0xFFE8F0F1), inkMuted = Color(0xFFA3B7BC), line = Color(0xFF31484D),
    primary = Color(0xFF86D3D1), onPrimary = Color(0xFF08292B), folder = Color(0xFF5D7A81),
    accentOnInk = Color(0xFF0A5F63),
    spines = mapOf(
        FileKind.Photo to SpineColor(Color(0xFFF2C25A), InkDark),
        FileKind.Video to SpineColor(Color(0xFFF0795C), InkDark),
        FileKind.App to SpineColor(Color(0xFF8C9FDB), InkDark),
        FileKind.Audio to SpineColor(Color(0xFF7CC7C6), InkDark),
        FileKind.Other to SpineColor(Color(0xFFEDB7C4), InkDark),
        FileKind.Document to SpineColor(Color(0xFFB9C9CF), InkDark),
    ),
)

/** "Hitam pekat": only the ground turns black, for OLED screens. */
val BlackRak = DarkRak.copy(ground = Color.Black)

val LocalRakColors = staticCompositionLocalOf { LightRak }
