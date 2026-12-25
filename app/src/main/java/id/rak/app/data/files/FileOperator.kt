package id.rak.app.data.files

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime

private const val CHUNK = 256 * 1024

/**
 * Copies, moves, renames and creates. The rules that keep files safe (SECURITY §2): a target name only ever holds a
 * complete file, a source is removed only after its copy was checked, and whatever gets replaced goes to the Trash.
 */
class FileOperator(
    private val disk: Disk,
    private val trash: TrashRepository,
    private val publish: suspend (List<PathChange>) -> Unit = {},
) {

    suspend fun transfer(
        request: TransferRequest,
        ask: suspend (Conflict) -> ConflictChoice,
        onProgress: (Progress) -> Unit,
        onChange: suspend (PathChange) -> Unit,
    ): TransferOutcome = withContext(Dispatchers.IO) {
        val target = Paths.get(request.targetDir)
        var sources = request.sources.map { Paths.get(it) }
        refusal(sources, target, request.move)?.let { return@withContext TransferOutcome.Rejected(it) }
        if (request.move) sources = sources.filter { it.parent != target }

        // A rename needs no space and no walk through the folder.
        val byRename = sources.filter { request.move && disk.volumeOf(it) == disk.volumeOf(target) }.toSet()
        val sizes = sources.filter { it !in byRename }.map { ensureActive(); disk.measure(it) }
        val bytes = sizes.sumOf { it.bytes }
        val free = disk.freeBytes(target)
        if (bytes > free) return@withContext TransferOutcome.Rejected(TransferError.NoSpace(bytes - free))

        val run = Run(request.move, bytes, sizes.sumOf { it.files } + byRename.size, ask, onProgress, onChange)
        onProgress(Progress(0, bytes, 0, run.totalFiles, sources.first().fileName.toString()))
        try {
            for (source in sources) run.place(source, target)
        } catch (cancelled: CancellationException) {
            run.removeEmptyFolders()
            throw cancelled
        }
        TransferOutcome.Finished(run.summary())
    }

    suspend fun rename(path: String, newName: String): NameOutcome = withContext(Dispatchers.IO) {
        val source = Paths.get(path)
        if (disk.isProtected(source)) return@withContext NameOutcome.Failed(NameError.Protected)
        naming(source.parent, newName, from = path) { target -> disk.rename(source, target) }
    }

    suspend fun createFolder(parent: String, name: String): NameOutcome =
        withContext(Dispatchers.IO) { naming(Paths.get(parent), name) { Files.createDirectory(it) } }

    suspend fun createTextFile(parent: String, name: String): NameOutcome =
        withContext(Dispatchers.IO) { naming(Paths.get(parent), name) { Files.createFile(it) } }

    private suspend fun naming(parent: Path, name: String, from: String? = null, act: (Path) -> Unit): NameOutcome {
        checkName(name)?.let { return NameOutcome.Failed(it) }
        val target = parent.resolve(name.trim())
        if (disk.volumeOf(target) == null || disk.isInTrash(target)) return NameOutcome.Failed(NameError.Protected)
        return try {
            withContext(NonCancellable) {
                act(target)
                publish(listOf(PathChange(from, target.toString())))
            }
            NameOutcome.Done(target.toString())
        } catch (_: java.nio.file.FileAlreadyExistsException) {
            NameOutcome.Failed(NameError.Taken)
        } catch (_: IOException) {
            NameOutcome.Failed(NameError.Failed)
        }
    }

    private fun refusal(sources: List<Path>, target: Path, move: Boolean): TransferError? {
        // Android's own folders may be copied, but only a user of a file manager from 2010 would move them.
        sources.firstOrNull { if (move) disk.isProtected(it) else disk.volumeOf(it) == null || disk.isInTrash(it) }
            ?.let { return TransferError.Protected(it.fileName.toString()) }
        if (disk.volumeOf(target) == null || disk.isInTrash(target)) return TransferError.Protected(target.fileName.toString())
        if (!Files.isDirectory(target)) return TransferError.TargetGone
        if (disk.isReadOnly(target) || move && sources.any(disk::isReadOnly)) return TransferError.ReadOnly
        val real = target.toRealPath()
        if (sources.any { Files.isDirectory(it, NOFOLLOW_LINKS) && real.startsWith(it.toRealPath()) }) return TransferError.IntoItself
        if (move && sources.all { it.parent == target }) return TransferError.AlreadyThere
        return null
    }

    /**
     * Takes in one file from elsewhere. [write] fills a hidden place and may come back to it after a broken connection;
     * the name in [dir] appears when the file is complete. Returns where it is, or null when the owner skipped it.
     */
    @Throws(IOException::class)
    suspend fun receive(
        dir: String, incoming: FileEntry, ask: suspend (Conflict) -> ConflictChoice, onChange: suspend (PathChange) -> Unit, write: suspend (File) -> Unit,
    ): String? = withContext(Dispatchers.IO) {
        val folder = Paths.get(dir)
        val wanted = folder.resolve(usableName(incoming.name))
        val taken = Files.isRegularFile(wanted)
        val choice = if (taken) ask(Conflict(incoming, entryOf(wanted))) else ConflictChoice.KeepBoth
        if (choice == ConflictChoice.Skip) return@withContext null
        val part = disk.newPart(folder)
        try {
            write(part.toFile())
            disk.sync(part)
            if (incoming.modifiedAt > 0) try { Files.setLastModifiedTime(part, FileTime.fromMillis(incoming.modifiedAt)) } catch (_: IOException) { /* some cards refuse, the content matters */ }
            val target = if (choice == ConflictChoice.Replace) wanted else freeName(folder, wanted.fileName.toString(), isDirectory = false)
            commit(part, target, replace = choice == ConflictChoice.Replace && exists(target))
            onChange(PathChange(null, target.toString()))
            target.toString()
        } finally {
            Files.deleteIfExists(part)
        }
    }

    /** The folder [name] in [dir], new or old, for a folder that comes from elsewhere. */
    @Throws(IOException::class)
    suspend fun receiveFolder(dir: String, name: String, onChange: suspend (PathChange) -> Unit): String = withContext(Dispatchers.IO) {
        val folder = Paths.get(dir)
        val wanted = folder.resolve(usableName(name))
        if (Files.isDirectory(wanted)) return@withContext wanted.toString()
        val target = freeName(folder, wanted.fileName.toString(), isDirectory = true)
        Files.createDirectory(target)
        onChange(PathChange(null, target.toString()))
        target.toString()
    }

    /** The moment a file gets its final name. The replaced file is back if this fails. */
    private suspend fun commit(from: Path, target: Path, replace: Boolean) = withContext(NonCancellable) {
        if (!replace) return@withContext disk.rename(from, target)
        // Find out about another volume before the old file is touched.
        if (disk.volumeOf(from) != disk.volumeOf(target)) throw AtomicMoveNotSupportedException(from.toString(), target.toString(), null)
        val old = trash.moveToTrash(listOf(target.toString())).ids.firstOrNull() ?: throw IOException("Cannot replace ${target.fileName}")
        try {
            disk.rename(from, target)
        } catch (error: IOException) {
            trash.restore(listOf(old))
            throw error
        }
    }

    private inner class Run(
        private val move: Boolean,
        private val totalBytes: Long,
        val totalFiles: Int,
        private val ask: suspend (Conflict) -> ConflictChoice,
        private val onProgress: (Progress) -> Unit,
        private val onChange: suspend (PathChange) -> Unit,
    ) {
        private var bytes = 0L
        private var files = 0
        private var done = 0
        private var skipped = 0
        private val failed = mutableListOf<String>()
        private val createdFolders = mutableListOf<Path>()

        fun summary() = Summary(done, skipped, failed.toList())

        /** Puts [source] into the folder [dir]. Problems with one file never stop the others. */
        suspend fun place(source: Path, dir: Path) {
            currentCoroutineContext().ensureActive()
            val name = source.fileName.toString()
            try {
                val attributes = Files.readAttributes(source, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
                val target = dir.resolve(name)
                when {
                    !exists(target) -> put(source, target, attributes)
                    source.parent == dir -> put(source, freeName(dir, name, attributes.isDirectory), attributes)
                    attributes.isDirectory && Files.isDirectory(target, NOFOLLOW_LINKS) -> fill(source, target, attributes, created = false)
                    // A folder and a file cannot replace each other without losing more than a file.
                    attributes.isDirectory || Files.isDirectory(target, NOFOLLOW_LINKS) -> put(source, freeName(dir, name, attributes.isDirectory), attributes)
                    else -> resolve(source, target, attributes)
                }
            } catch (_: IOException) {
                failed += name
                report(name)
            }
        }

        private suspend fun resolve(source: Path, target: Path, attributes: BasicFileAttributes) {
            when (ask(Conflict(entryOf(source), entryOf(target)))) {
                ConflictChoice.Skip -> {
                    skipped++
                    bytes += attributes.size()
                    files++
                    report(source.fileName.toString())
                }
                ConflictChoice.KeepBoth -> put(source, freeName(target.parent, target.fileName.toString(), isDirectory = false), attributes)
                ConflictChoice.Replace -> put(source, target, attributes, replace = true)
            }
        }

        private suspend fun put(source: Path, target: Path, attributes: BasicFileAttributes, replace: Boolean = false) {
            if (move) try {
                commit(source, target, replace)
                finished(source, target)
                return
            } catch (_: AtomicMoveNotSupportedException) {
                // Another volume: copy, check, then remove the source.
            }
            when {
                attributes.isDirectory -> {
                    Files.createDirectory(target)
                    createdFolders.add(target)
                    fill(source, target, attributes, created = true)
                }
                attributes.isSymbolicLink -> {
                    Files.createSymbolicLink(target, Files.readSymbolicLink(source))
                    if (move) Files.delete(source)
                    finished(source, target)
                }
                attributes.isRegularFile -> {
                    copy(source, target, attributes, replace)
                    if (move) Files.delete(source)
                    finished(source, target)
                }
                else -> throw IOException("Not a file")
            }
        }

        private suspend fun fill(source: Path, target: Path, attributes: BasicFileAttributes, created: Boolean) {
            val children = source.toFile().listFiles() ?: throw IOException("Cannot read ${source.fileName}")
            if (children.isEmpty() && created) done++
            for (child in children.map { entryOf(it.toPath()) }.sortedFor(FolderView())) place(source.resolve(child.name), target)
            if (created) keepDate(target, attributes)
            // Whatever failed or was skipped is still in there, and then the folder stays too.
            if (move && source.toFile().list()?.isEmpty() == true) Files.delete(source)
        }

        private suspend fun copy(source: Path, target: Path, attributes: BasicFileAttributes, replace: Boolean) {
            val name = source.fileName.toString()
            val part = disk.newPart(target)
            val before = bytes
            try {
                Files.newInputStream(source).use { input ->
                    disk.openForWrite(part).use { output ->
                        val buffer = ByteArray(CHUNK)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            bytes += count
                            report(name)
                        }
                    }
                }
                disk.sync(part)
                val copied = bytes - before
                if (Files.size(part) != copied || Files.size(source) != copied) throw IOException("Copy of $name is incomplete")
                keepDate(part, attributes)
                commit(part, target, replace)
            } catch (error: Throwable) {
                bytes = before + if (error is IOException) attributes.size() else 0
                Files.deleteIfExists(part)
                throw error
            }
        }

        private suspend fun finished(source: Path, target: Path) {
            done++
            files++
            report(source.fileName.toString())
            onChange(PathChange(if (move) source.toString() else null, target.toString()))
        }

        private fun report(name: String) = onProgress(Progress(bytes.coerceAtMost(totalBytes), totalBytes, files, totalFiles, name))

        private fun keepDate(target: Path, attributes: BasicFileAttributes) {
            try { Files.setLastModifiedTime(target, attributes.lastModifiedTime()) } catch (_: IOException) { /* some cards refuse, the content matters */ }
        }

        fun removeEmptyFolders() = createdFolders.asReversed().forEach { folder ->
            if (folder.toFile().list()?.isEmpty() == true) try { Files.delete(folder) } catch (_: IOException) { /* then it stays, empty */ }
        }
    }
}

internal fun entryOf(path: Path): FileEntry {
    val attributes = try {
        Files.readAttributes(path, BasicFileAttributes::class.java)
    } catch (_: IOException) { // a link to nowhere
        Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
    }
    return FileEntry(
        path = path.toString(), name = path.fileName.toString(), isDirectory = attributes.isDirectory,
        size = if (attributes.isDirectory) 0 else attributes.size(), modifiedAt = attributes.lastModifiedTime().toMillis(),
    )
}
