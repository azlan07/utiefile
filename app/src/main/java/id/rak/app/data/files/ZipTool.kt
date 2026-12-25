package id.rak.app.data.files

import id.rak.app.core.FileKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.attribute.FileTime
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

private const val CHUNK = 256 * 1024
private const val MAX_ENTRIES = 100_000

sealed interface ZipListing {
    data class Ready(private val entries: List<FileEntry>) : ZipListing {
        private val byFolder = entries.groupBy { it.path.substringBeforeLast('/', "") }
        val files = entries.count { !it.isDirectory }
        val bytes = entries.sumOf { it.size }

        /** [folder] is "" for the top, otherwise "a/b". Paths of the entries are relative to the ZIP. */
        fun children(folder: String): List<FileEntry> = byFolder[folder].orEmpty().sortedFor(FolderView())
    }
    data object Encrypted : ZipListing
    data object Broken : ZipListing
}

/**
 * Looks into, extracts and creates ZIP files. SECURITY §1: a name inside a ZIP never decides about a place outside the
 * new folder, and a ZIP never fills the storage. Everything is built out of sight and appears at once when it is complete.
 */
class ZipTool(private val disk: Disk, private val maxEntries: Int = MAX_ENTRIES) {

    suspend fun list(path: String): ZipListing = withContext(Dispatchers.IO) {
        try {
            if (isEncrypted(File(path))) return@withContext ZipListing.Encrypted
            open(path).use { zip ->
                val entries = LinkedHashMap<String, FileEntry>()
                for (entry in zip.entries().asSequence().take(maxEntries)) {
                    val name = safeName(entry.name) ?: continue
                    val at = entry.time.coerceAtLeast(0)
                    var parent = name.substringBeforeLast('/', "")
                    while (parent.isNotEmpty() && parent !in entries) { // many ZIPs do not mention their folders
                        entries[parent] = FileEntry(parent, parent.substringAfterLast('/'), isDirectory = true, 0, at)
                        parent = parent.substringBeforeLast('/', "")
                    }
                    entries[name] = FileEntry(name, name.substringAfterLast('/'), entry.isDirectory, if (entry.isDirectory) 0 else entry.size.coerceAtLeast(0), at)
                }
                ZipListing.Ready(entries.values.toList())
            }
        } catch (_: IOException) {
            ZipListing.Broken
        }
    }

    /** Into a new folder in [targetDir] that is named after the ZIP. */
    suspend fun extract(path: String, targetDir: String, onProgress: (Progress) -> Unit, onChange: suspend (PathChange) -> Unit): TransferOutcome = withContext(Dispatchers.IO) {
        val target = Paths.get(targetDir)
        refusal(target)?.let { return@withContext TransferOutcome.Rejected(it) }
        try {
            if (isEncrypted(File(path))) return@withContext TransferOutcome.Rejected(TransferError.Encrypted)
            open(path).use { zip ->
                if (zip.size() > maxEntries) return@withContext TransferOutcome.Rejected(TransferError.TooManyFiles)
                val entries = zip.entries().toList()
                val bytes = entries.sumOf { it.size.coerceAtLeast(0) }
                val free = disk.freeBytes(target)
                if (bytes > free) return@withContext TransferOutcome.Rejected(TransferError.NoSpace(bytes - free))
                assemble(target, File(path).nameWithoutExtension, isDirectory = true, onChange) { part ->
                    Files.createDirectory(part)
                    unpack(zip, entries, part, bytes, free, onProgress)
                }
            }
        } catch (_: ZipException) {
            TransferOutcome.Rejected(TransferError.BrokenArchive)
        } catch (full: NoRoom) {
            TransferOutcome.Rejected(TransferError.NoSpace(full.missing))
        }
    }

    private suspend fun unpack(zip: ZipFile, entries: List<ZipEntry>, into: Path, bytes: Long, free: Long, onProgress: (Progress) -> Unit): Summary {
        val files = entries.count { !it.isDirectory }
        val failed = mutableListOf<String>()
        var written = 0L
        var done = 0
        for (entry in entries) {
            currentCoroutineContext().ensureActive()
            val name = safeName(entry.name)
            if (name == null) { failed += entry.name; continue }
            val file = into.resolve(name).normalize()
            if (!file.startsWith(into)) { failed += entry.name; continue } // safeName already sees to this; a second lock costs nothing
            try {
                if (entry.isDirectory) { Files.createDirectories(file); continue }
                Files.createDirectories(file.parent)
                zip.getInputStream(entry).use { input ->
                    disk.openForWrite(file).use { output ->
                        copy(input, output) { count ->
                            written += count
                            if (written > free) throw NoRoom(written - free) // the size in the ZIP was a lie
                            onProgress(Progress(written.coerceAtMost(bytes), bytes, done, files, file.fileName.toString()))
                        }
                    }
                }
                if (entry.time > 0) Files.setLastModifiedTime(file, FileTime.fromMillis(entry.time))
                done++
                onProgress(Progress(written.coerceAtMost(bytes), bytes, done, files, file.fileName.toString()))
            } catch (full: NoRoom) {
                throw full
            } catch (_: IOException) { // damaged, or two entries with one name
                failed += entry.name
            }
        }
        return Summary(done, failed = failed)
    }

    suspend fun create(sources: List<String>, targetDir: String, name: String, onProgress: (Progress) -> Unit, onChange: suspend (PathChange) -> Unit): TransferOutcome = withContext(Dispatchers.IO) {
        val target = Paths.get(targetDir)
        refusal(target)?.let { return@withContext TransferOutcome.Rejected(it) }
        val size = disk.measure(sources)
        val free = disk.freeBytes(target)
        if (size.bytes > free) return@withContext TransferOutcome.Rejected(TransferError.NoSpace(size.bytes - free))
        val failed = mutableListOf<String>()
        var written = 0L
        var done = 0
        assemble(target, name, isDirectory = false, onChange) { part ->
            ZipOutputStream(disk.openForWrite(part)).use { zip ->
                suspend fun add(file: Path, path: String) {
                    currentCoroutineContext().ensureActive()
                    if (Files.isSymbolicLink(file)) return
                    if (Files.isDirectory(file, NOFOLLOW_LINKS)) {
                        zip.putNextEntry(ZipEntry("$path/"))
                        zip.closeEntry()
                        for (child in file.toFile().list().orEmpty().sorted()) add(file.resolve(child), "$path/$child")
                        return
                    }
                    val input = try {
                        Files.newInputStream(file)
                    } catch (_: IOException) {
                        failed += path
                        return
                    }
                    input.use {
                        // Pictures, music and videos are packed already; trying again only costs time and battery.
                        zip.setLevel(if (FileKind.of(path) in packed || extensionOf(path) in packedExtensions) Deflater.NO_COMPRESSION else Deflater.DEFAULT_COMPRESSION)
                        zip.putNextEntry(ZipEntry(path).apply { time = Files.getLastModifiedTime(file).toMillis() })
                        copy(input, zip) { count ->
                            written += count
                            onProgress(Progress(written.coerceAtMost(size.bytes), size.bytes, done, size.files, file.fileName.toString()))
                        }
                        zip.closeEntry()
                    }
                    done++
                }
                for (source in sources.map { Paths.get(it) }) add(source, source.fileName.toString())
            }
            disk.sync(part)
            Summary(done, failed = failed)
        }
    }

    /** [build] works on a hidden place; its result gets the real name only when it is complete. */
    private suspend fun assemble(dir: Path, name: String, isDirectory: Boolean, onChange: suspend (PathChange) -> Unit, build: suspend (Path) -> Summary): TransferOutcome {
        val part = disk.newPart(dir)
        try {
            val summary = build(part)
            withContext(NonCancellable) {
                val target = freeName(dir, name, isDirectory)
                disk.rename(part, target)
                onChange(PathChange(null, target.toString()))
            }
            return TransferOutcome.Finished(summary)
        } catch (error: Throwable) {
            withContext(NonCancellable) { if (exists(part)) try { disk.deleteTree(part) } catch (_: IOException) { /* the next start clears it */ } }
            if (error is CancellationException || error is ZipException || error is NoRoom || error !is IOException) throw error
            return TransferOutcome.Rejected(TransferError.WriteFailed)
        }
    }

    private fun refusal(target: Path): TransferError? = when {
        disk.volumeOf(target) == null || disk.isInTrash(target) -> TransferError.Protected(target.fileName.toString())
        !Files.isDirectory(target) -> TransferError.TargetGone
        disk.isReadOnly(target) -> TransferError.ReadOnly
        else -> null
    }

    private suspend inline fun copy(input: InputStream, output: OutputStream, onChunk: (Int) -> Unit) {
        val buffer = ByteArray(CHUNK)
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer)
            if (count < 0) return
            output.write(buffer, 0, count)
            onChunk(count)
        }
    }

    private class NoRoom(val missing: Long) : IOException()

    private companion object {
        val packed = setOf(FileKind.Photo, FileKind.Video, FileKind.Audio, FileKind.App)
        val packedExtensions = setOf("zip", "rar", "7z", "gz", "xz", "zst", "docx", "xlsx", "pptx", "odt", "ods", "epub")

        /** ZIPs from old Windows programs do not say which letters they use; it is almost always this set. */
        fun open(path: String): ZipFile = try {
            ZipFile(File(path), Charsets.UTF_8).also { zip -> zip.entries().asSequence().forEach { if ('\uFFFD' in it.name) { zip.close(); throw IllegalArgumentException() } } }
        } catch (_: IllegalArgumentException) {
            openOld(path)
        } catch (error: ZipException) {
            if (error.message?.contains("entry name", ignoreCase = true) == true) openOld(path) else throw error
        }

        private fun openOld(path: String) = ZipFile(File(path), if (Charset.isSupported("IBM437")) Charset.forName("IBM437") else Charsets.ISO_8859_1)
    }
}

/** The path inside a ZIP without detours, or null when it leads out of the ZIP's own folder. */
internal fun safeName(name: String): String? {
    val parts = name.replace('\\', '/').split('/')
    if (parts.first().isEmpty() || '\u0000' in name) return null
    val path = ArrayDeque<String>()
    for (part in parts) when (part) {
        "", "." -> Unit
        ".." -> path.removeLastOrNull() ?: return null
        else -> path.addLast(part)
    }
    return path.joinToString("/").ifEmpty { null }
}

/** Android's reader calls a ZIP with a password damaged, so the flag is read from the directory at its end. */
@Throws(IOException::class)
internal fun isEncrypted(file: File): Boolean = RandomAccessFile(file, "r").use { raf ->
    val tail = ByteArray(minOf(raf.length(), 65_557L).toInt()) // the end record and the longest possible comment
    raf.seek(raf.length() - tail.size)
    raf.readFully(tail)
    val end = (tail.size - 22 downTo 0).firstOrNull { tail.signature(it) == 0x06054b50 } ?: throw ZipException("No directory")
    val count = tail.short(end + 10)
    var at = tail.int(end + 16).toLong() and 0xFFFFFFFFL
    val head = ByteArray(46)
    repeat(count) {
        if (at + head.size > raf.length()) return@use false // ZIP64 or damaged: the reader will tell
        raf.seek(at)
        raf.readFully(head)
        if (head.signature(0) != 0x02014b50) return@use false
        if (head.short(8) and 1 != 0) return@use true
        at += head.size + head.short(28) + head.short(30) + head.short(32)
    }
    false
}

private fun ByteArray.short(at: Int) = (this[at].toInt() and 0xFF) or (this[at + 1].toInt() and 0xFF shl 8)
private fun ByteArray.int(at: Int) = short(at) or (short(at + 2) shl 16)
private fun ByteArray.signature(at: Int) = int(at)
