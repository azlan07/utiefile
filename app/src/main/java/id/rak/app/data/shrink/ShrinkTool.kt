package id.rak.app.data.shrink

import id.rak.app.data.files.Disk
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.PathChange
import id.rak.app.data.files.Progress
import id.rak.app.data.files.Summary
import id.rak.app.data.files.TransferError
import id.rak.app.data.files.TransferOutcome
import id.rak.app.data.files.TrashRepository
import id.rak.app.data.files.exists
import id.rak.app.data.files.extensionOf
import id.rak.app.data.files.freeName
import id.rak.app.data.files.usableName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

private val PICTURES = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "bmp")
private val OFFICE = setOf("docx", "docm", "pptx", "pptm", "xlsx", "xlsm")

val FileEntry.canShrink get() = !isDirectory && (extension == "pdf" || extension in PICTURES || extension in OFFICE)

/** What came out of one file. [path] is null when there was nothing to gain. */
private class Result(val path: Path?, val saved: Long = 0)

/**
 * Makes pictures, PDFs and Office files smaller, one after the other. Everything is built out of sight. An original is never written to: it stays, or it goes to the Trash after the new file is complete.
 */
class ShrinkTool(
    private val disk: Disk, private val trash: () -> TrashRepository,
    /** "Foto" becomes "Foto (kecil)". */
    private val smallName: (String) -> String,
) {
    /** [replace] puts the smaller file where the original was, and the original into the Trash. */
    suspend fun shrink(sources: List<String>, level: ShrinkLevel, replace: Boolean, onProgress: (Progress) -> Unit, onChange: suspend (PathChange) -> Unit): TransferOutcome = each(sources, onProgress) { source, isCancelled, progress ->
        val dir = source.parent
        val name = source.fileName.toString()
        val file = source.toFile()
        building(dir) { part ->
            val ending = when (extensionOf(name)) {
                "pdf" -> { val pages = disk.openForWrite(part).buffered(1 shl 16).use { shrinkPdf(file, it, level, isCancelled, progress) }; checkPdf(part.toFile(), pages); null }
                in OFFICE -> { disk.openForWrite(part).buffered(1 shl 16).use { shrinkOffice(file, it, level, isCancelled, progress) }; checkZip(part.toFile()); null }
                else -> { val ending = disk.openForWrite(part).buffered(1 shl 16).use { shrinkPicture(file, it, level) }; if (ending == "jpg") keepNotes(file, part.toFile()); ending.takeUnless { it == extensionOf(name) || it == "jpg" && extensionOf(name) == "jpeg" } }
            }
            val before = Files.size(source)
            val after = Files.size(part)
            if (after > before * WORTH_IT) return@building Result(null)
            try { Files.setLastModifiedTime(part, Files.getLastModifiedTime(source)) } catch (_: IOException) { /* some cards refuse */ }
            val base = name.substringBeforeLast('.')
            val tail = if (ending == null) name.substring(base.length) else ".$ending"
            val copy = freeName(dir, usableName(smallName(base) + tail), isDirectory = false)
            Result(place(part, copy, if (replace) source to base + tail else null, onChange), before - after)
        }
    }

    /** At every moment at least one complete file has a name: first the new one appears, then the old one goes, then the new one takes its place. */
    private suspend fun place(part: Path, target: Path, instead: Pair<Path, String>?, onChange: suspend (PathChange) -> Unit): Path = withContext(NonCancellable) {
        disk.sync(part)
        disk.rename(part, target)
        var here = target
        if (instead != null && trash().moveToTrash(listOf(instead.first.toString())).failed.isEmpty()) {
            val wanted = freeName(target.parent, instead.second, isDirectory = false)
            try { disk.rename(target, wanted); here = wanted } catch (_: IOException) { /* it keeps the other name */ }
        }
        onChange(PathChange(null, here.toString()))
        here
    }

    /** A hidden place in [dir]'s storage that is gone afterwards, whatever happens. */
    private suspend fun building(dir: Path, build: suspend (Path) -> Result): Result {
        val part = disk.newPart(dir)
        try {
            return build(part)
        } finally {
            withContext(NonCancellable) { try { Files.deleteIfExists(part) } catch (_: IOException) { /* the next start clears it */ } }
        }
    }

    private suspend fun each(sources: List<String>, onProgress: (Progress) -> Unit, work: suspend (Path, isCancelled: () -> Unit, progress: (Float) -> Unit) -> Result): TransferOutcome = withContext(Dispatchers.IO) {
        val context = currentCoroutineContext()
        val sizes = sources.map { File(it).length() }
        val total = sizes.sum()
        val failed = LinkedHashMap<String, TransferError>()
        val made = mutableListOf<String>()
        var already = 0
        var saved = 0L
        var before = 0L
        sources.forEachIndexed { index, path ->
            context.ensureActive()
            val source = Paths.get(path)
            val name = source.fileName.toString()
            val report = { part: Float -> onProgress(Progress((before + sizes[index] * part.coerceIn(0f, 1f)).toLong(), total, index, sources.size, name)) }
            report(0f)
            val problem = refusal(source, sizes[index]) ?: try {
                val result = work(source, { context.ensureActive() }, report)
                if (result.path == null) already++ else made += result.path.toString()
                saved += result.saved
                null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                errorOf(error)
            }
            if (problem != null) failed[name] = problem
            before += sizes[index]
        }
        // One file needs no list to say what is wrong with it.
        failed.values.singleOrNull()?.takeIf { sources.size == 1 }?.let { return@withContext TransferOutcome.Rejected(it) }
        TransferOutcome.Finished(Summary(made.size, failed = failed.keys.toList(), already = already, reasons = failed, made = made, saved = saved))
    }

    private fun refusal(source: Path, size: Long): TransferError? {
        val dir = source.parent
        return when {
            disk.volumeOf(source) == null || disk.isOwn(source) -> TransferError.Protected(dir.fileName.toString())
            !exists(source) -> TransferError.TargetGone
            disk.isReadOnly(dir) -> TransferError.ReadOnly
            disk.freeBytes(dir) < size -> TransferError.NoSpace(size - disk.freeBytes(dir))
            else -> null
        }
    }

    /** Documents come from anywhere, so whatever they set off is their fault, not the end of utiefile. */
    private fun errorOf(error: Throwable): TransferError = when (error) {
        is DocumentProblem -> when (error.reason) {
            DocumentProblem.Reason.Locked -> TransferError.LockedDocument
            DocumentProblem.Reason.Broken -> TransferError.BrokenDocument
            DocumentProblem.Reason.Signed -> TransferError.SignedDocument
            DocumentProblem.Reason.TooLarge -> TransferError.TooLarge
            DocumentProblem.Reason.Animated -> TransferError.Animated
        }
        is OutOfMemoryError, is StackOverflowError -> TransferError.TooLarge
        is IOException -> TransferError.WriteFailed
        is RuntimeException -> TransferError.BrokenDocument
        else -> throw error
    }

    private companion object {
        /** Less gain than this is not worth a second copy. */
        const val WORTH_IT = 0.95
    }
}
