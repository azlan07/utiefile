package id.rak.app.data.files

import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path

const val MAX_NAME_BYTES = 255

/** SD cards refuse these, so a name with them could never be copied there. */
private const val FORBIDDEN = "/\\:*?\"<>|"

private val doubleExtensions = listOf(".tar.gz", ".tar.bz2", ".tar.xz", ".tar.zst")

fun checkName(name: String): NameError? {
    val clean = name.trim()
    if (clean.isEmpty() || clean == "." || clean == "..") return NameError.Empty
    clean.firstOrNull { it in FORBIDDEN || it.isISOControl() }?.let { return NameError.Forbidden(it) }
    if (clean.toByteArray().size > MAX_NAME_BYTES) return NameError.TooLong
    return null
}

/** A name from elsewhere, made fit for this phone: "Nota 1/2" becomes "Nota 1_2". */
fun usableName(name: String): String {
    val clean = name.map { if (it in FORBIDDEN || it.isISOControl()) '_' else it }.joinToString("").trim().ifEmpty { "_" }
    if (clean == "." || clean == "..") return "_"
    val suffix = suffixOf(clean, isDirectory = false).takeIf { it.length < 16 }.orEmpty()
    return clean.removeSuffix(suffix).fitIn(MAX_NAME_BYTES - suffix.toByteArray().size) + suffix
}

internal fun exists(path: Path) = Files.exists(path, NOFOLLOW_LINKS)

/** The part of a file name that stays when it is numbered or renamed: ".txt", ".tar.gz" or nothing. */
fun suffixOf(name: String, isDirectory: Boolean): String {
    if (isDirectory) return ""
    doubleExtensions.firstOrNull { name.length > it.length && name.endsWith(it, ignoreCase = true) }?.let { return name.takeLast(it.length) }
    val dot = name.lastIndexOf('.')
    return if (dot <= 0) "" else name.substring(dot)
}

/** [name] itself, or "name (1).txt" and so on when it is taken. A number that is already in the name is part of the name. */
fun freeName(dir: Path, name: String, isDirectory: Boolean): Path = dir.resolve(freeName(name, isDirectory) { exists(dir.resolve(it)) })

fun freeName(name: String, isDirectory: Boolean, isTaken: (String) -> Boolean): String {
    if (!isTaken(name)) return name
    val suffix = suffixOf(name, isDirectory)
    val base = name.removeSuffix(suffix)
    var number = 1
    while (true) {
        val tail = " ($number)$suffix"
        val candidate = base.fitIn(MAX_NAME_BYTES - tail.toByteArray().size) + tail
        if (!isTaken(candidate)) return candidate
        number++
    }
}

private fun String.fitIn(bytes: Int): String {
    var text = this
    while (text.toByteArray().size > bytes) text = text.substring(0, text.offsetByCodePoints(text.length, -1))
    return text
}
