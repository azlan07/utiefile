package id.rak.app.data.music

import androidx.compose.runtime.Immutable
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

@Immutable
data class LyricLine(val atMs: Long, val text: String)

/** [timed] is false for plain text, which can be read but does not follow the song. */
@Immutable
data class Lyrics(val lines: List<LyricLine>, val timed: Boolean) {
    /** The line that is sung at [positionMs], or -1 before the first one. */
    fun lineAt(positionMs: Long): Int {
        if (!timed) return -1
        val found = lines.binarySearchBy(positionMs) { it.atMs }
        if (found < 0) return -found - 2
        return lines.indexOfLast { it.atMs == positionMs } // two voices can begin at the same moment
    }
}

private val STAMP = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
private val WORD_STAMP = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")
private val TAG = Regex("""\[([A-Za-z#]+):(.*)]""")

/** Null when there is nothing to sing in [text]. */
fun parseLrc(text: String): Lyrics? {
    val timed = mutableListOf<LyricLine>()
    val plain = mutableListOf<String>()
    var offset = 0L
    for (raw in text.removePrefix("\uFEFF").lineSequence()) {
        val line = raw.trim()
        var rest = 0
        val stamps = generateSequence(STAMP.matchAt(line, 0)) { STAMP.matchAt(line, it.range.last + 1) }.onEach { rest = it.range.last + 1 }.map(::millis).toList()
        if (stamps.isEmpty()) {
            val tag = TAG.matchEntire(line)
            if (tag == null) plain += line else if (tag.groupValues[1].equals("offset", ignoreCase = true)) offset = tag.groupValues[2].trim().toLongOrNull() ?: 0
        } else {
            val words = line.substring(rest).replace(WORD_STAMP, "").trim()
            stamps.mapTo(timed) { LyricLine(it, words) }
        }
    }
    // A positive offset means that the words come earlier.
    if (timed.isNotEmpty()) return Lyrics(timed.map { it.copy(atMs = (it.atMs - offset).coerceAtLeast(0)) }.sortedBy { it.atMs }, timed = true)
    val body = plain.dropWhile(String::isEmpty).dropLastWhile(String::isEmpty)
    return if (body.isEmpty()) null else Lyrics(body.map { LyricLine(0, it) }, timed = false)
}

private fun millis(stamp: MatchResult): Long {
    val (minutes, seconds, fraction) = stamp.destructured
    return (minutes.toLong() * 60 + seconds.toLong()) * 1000 + if (fraction.isEmpty()) 0 else fraction.padEnd(3, '0').toLong()
}

private const val MAX_BYTES = 1_000_000L

/** `Lagu.lrc` next to `Lagu.mp3`. Blocking. */
fun lyricsBeside(song: String): Lyrics? = try {
    val file = listOf(".lrc", ".LRC", ".Lrc").map { File(song.substringBeforeLast('.') + it) }.firstOrNull { it.isFile }
    if (file == null || file.length() > MAX_BYTES) null else parseLrc(decode(file.readBytes()))
} catch (_: IOException) {
    null
}

/** Old lyrics files are often not UTF-8. */
private fun decode(bytes: ByteArray): String {
    val wide = bytes.size >= 2 && (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() || bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte())
    if (wide) return String(bytes, Charsets.UTF_16)
    return try {
        Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
    } catch (_: CharacterCodingException) {
        String(bytes, charset("windows-1252"))
    }
}
