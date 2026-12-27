package id.rak.app.data.vault

import id.rak.app.data.files.Conflict
import id.rak.app.data.files.ConflictChoice
import id.rak.app.data.files.Disk
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.FileOperator
import id.rak.app.data.files.PathChange
import id.rak.app.data.files.Progress
import id.rak.app.data.files.Summary
import id.rak.app.data.files.TransferError
import id.rak.app.data.files.TransferOutcome
import id.rak.app.data.files.VAULT_DIR
import id.rak.app.data.files.entryOf
import id.rak.app.data.files.exists
import id.rak.app.data.files.usableName
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.attribute.BasicFileAttributes
import java.security.DigestInputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

const val BACKUP_SUFFIX = ".utievault"

/** [id] is the name of the locked file, which says nothing. */
data class LockedFile(val id: String, val meta: LockedMeta) {
    /** For the lists and icons that know files. */
    val entry = FileEntry("vault:$id", meta.name, false, meta.size, meta.modifiedAt)
}

sealed interface VaultState {
    /** Not looked at yet. */
    data object Unknown : VaultState
    /** There is no vault on this phone. */
    data object None : VaultState
    /** [withPhone] when the phone's own lock opens it as well. */
    data class Locked(val withPhone: Boolean) : VaultState
    /** [damaged] files are there but cannot be read. */
    data class Open(val files: List<LockedFile>, val damaged: Int, val withPhone: Boolean) : VaultState
}

/** Lets work that has to wait for its turn go on after the vault was locked again. */
class VaultKey internal constructor(internal val bytes: ByteArray)

/**
 * The locked folder: `<phone>/.utiefile-terkunci`. The main key is in memory only between [unlock] and [lock]. Work that
 * is under way keeps its own [VaultKey], so locking never leaves a file half done.
 */
class Vault(
    private val disk: Disk,
    /** The phone's own storage. */
    private val phone: () -> String,
    private val operator: FileOperator,
    private val device: DeviceLock,
    /** Private to the app: the key for the phone's own lock, and copies that other apps look at. */
    private val privateDir: File,
    private val viewDir: File,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val rounds: Int = PasswordLock.ROUNDS,
) {
    private val _state = MutableStateFlow<VaultState>(VaultState.Unknown)
    val state: StateFlow<VaultState> = _state.asStateFlow()

    @Volatile private var master: ByteArray? = null
    private val turn = Mutex()

    private val dir: Path get() = Paths.get(phone()).resolve(VAULT_DIR)
    private val lockFile get() = dir.resolve(LOCK_FILE)
    private val deviceFile get() = privateDir.resolve("vault.key")

    /** Finds out whether there is a vault. */
    suspend fun look() = work { if (master == null) _state.value = closed() else show() }

    private fun closed() = if (exists(lockFile)) VaultState.Locked(device.isSet && deviceFile.exists()) else VaultState.None

    /** False when there is one already, or when it cannot be written. */
    suspend fun create(password: String): Boolean = work {
        if (exists(lockFile) || password.length < MIN_PASSWORD) return@work false
        val new = PasswordLock.newMaster()
        try { writeLock(PasswordLock.of(new, password, rounds)) } catch (_: IOException) { return@work false }
        openWith(new)
        true
    }

    suspend fun unlock(password: String): Boolean = work {
        val key = readLock()?.open(password) ?: return@work false
        openWith(key)
        true
    }

    /** After [DeviceLock.confirm]. When this fails the phone's lock has changed, and only the password helps. */
    suspend fun unlockWithPhone(): Boolean = work {
        val key = try { deviceFile.readBytes() } catch (_: IOException) { null }?.let(device::unwrap)
        // The vault may have been replaced by another one since.
        if (key == null || PasswordLock.idOf(key) != readLock()?.id) {
            forgetPhone()
            _state.value = closed()
            return@work false
        }
        openWith(key)
        true
    }

    /** After [DeviceLock.confirm] when switching on. */
    suspend fun usePhone(on: Boolean): Boolean = work {
        val key = master ?: return@work false
        val done = if (!on) { forgetPhone(); true } else device.wrap(key)?.let { wrapped -> try { deviceFile.writeBytes(wrapped); true } catch (_: IOException) { false } } ?: false
        show()
        done
    }

    /** Only the wrapping changes. Backups made before keep the old password. */
    suspend fun changePassword(password: String): Boolean = work {
        val key = master ?: return@work false
        if (password.length < MIN_PASSWORD) return@work false
        try { writeLock(PasswordLock.of(key, password, rounds)); true } catch (_: IOException) { false }
    }

    suspend fun checkPassword(password: String): Boolean = work { readLock()?.open(password) != null }

    fun lock() {
        leaving?.cancel()
        scope.launch {
            work {
                master?.fill(0)
                master = null
                clearViews()
                if (_state.value != VaultState.Unknown) _state.value = closed()
            }
        }
    }

    private var leaving: Job? = null
    private var leftAt: Long? = null

    /** The app went out of sight. It may be asleep when the minute is over, so [cameBack] looks at the clock again. */
    fun left() {
        leftAt = clock()
        leaving?.cancel()
        leaving = scope.launch { delay(PATIENCE_MILLIS); lock() }
    }

    fun cameBack() {
        leaving?.cancel()
        leftAt?.let { if (clock() - it >= PATIENCE_MILLIS) lock() else scope.launch { work { clearViews() } } }
        leftAt = null
    }

    /** For work that begins now. Null while locked. */
    fun key(): VaultKey? = master?.let { VaultKey(it.copyOf()) }

    /** Encrypts, reads back, and only then removes the original. Folders are taken apart; their files know where they were. */
    suspend fun add(key: VaultKey, paths: List<String>, onProgress: (Progress) -> Unit, onChange: suspend (PathChange) -> Unit): TransferOutcome = withContext(Dispatchers.IO) {
        val sources = paths.map { Paths.get(it) }
        sources.firstOrNull(disk::isProtected)?.let { return@withContext TransferOutcome.Rejected(TransferError.Protected(it.fileName.toString())) }
        if (sources.any(disk::isReadOnly)) return@withContext TransferOutcome.Rejected(TransferError.ReadOnly)
        val files = sources.flatMap(::filesIn)
        val total = files.sumOf { it.size }
        // On the phone itself each original makes room for the next, so one file has to fit twice, not all of them.
        val need = files.maxOfOrNull { it.size }.let { largest -> maxOf(largest ?: 0, files.filter { disk.volumeOf(Paths.get(it.path)) != disk.volumeOf(dir) }.sumOf { it.size }) }
        val free = disk.freeBytes(dir.parent)
        if (need > free) return@withContext TransferOutcome.Rejected(TransferError.NoSpace(need - free))
        prepareDir()

        val count = Counter(total, files.size, onProgress)
        val failed = mutableListOf<String>()
        for (file in files) {
            ensureActive()
            try {
                lockOne(key.bytes, file, count) { ensureActive() }
                onChange(PathChange(file.path, null))
            } catch (_: IOException) {
                failed += file.name
            }
            count.fileDone(file)
        }
        for (source in sources) if (Files.isDirectory(source, NOFOLLOW_LINKS)) removeEmptied(source, onChange)
        show()
        TransferOutcome.Finished(Summary(files.size - failed.size, 0, failed))
    }

    private suspend fun lockOne(key: ByteArray, file: FileEntry, count: Counter, check: () -> Unit) {
        val source = Paths.get(file.path)
        val target = dir.resolve("${UUID.randomUUID()}$FILE_SUFFIX")
        val part = disk.newPart(target)
        try {
            val before = MessageDigest.getInstance("SHA-256")
            Files.newInputStream(source).use { input ->
                disk.openForWrite(part).use { output ->
                    VaultFormat.lock(key, LockedMeta(file.name, source.parent.toString(), file.size, file.modifiedAt), DigestInputStream(input, before), output) { check(); count.bytes(it, file.name) }
                }
            }
            disk.sync(part)
            val after = MessageDigest.getInstance("SHA-256")
            val size = Files.newInputStream(part).buffered().use { VaultFormat.open(key, it).second.copyTo(DigestOutputStream(Nowhere(check), after), VaultFormat.PIECE) }
            if (size != file.size || !MessageDigest.isEqual(before.digest(), after.digest())) throw IOException("The locked copy differs")
            val now = entryOf(source)
            if (now.size != file.size || now.modifiedAt != file.modifiedAt) throw IOException("The file changed meanwhile")
            withContext(NonCancellable) {
                disk.rename(part, target)
                try { Files.delete(source) } catch (error: IOException) { Files.deleteIfExists(target); throw error } // both would be one too many
            }
        } finally {
            Files.deleteIfExists(part)
        }
    }

    /** Back to where they came from, or to Download when that place is gone. */
    suspend fun takeOut(key: VaultKey, files: List<LockedFile>, ask: suspend (Conflict) -> ConflictChoice, onProgress: (Progress) -> Unit, onChange: suspend (PathChange) -> Unit): TransferOutcome = withContext(Dispatchers.IO) {
        val largest = files.maxOfOrNull { it.meta.size } ?: 0
        val free = disk.freeBytes(dir)
        if (largest > free) return@withContext TransferOutcome.Rejected(TransferError.NoSpace(largest - free))
        val count = Counter(files.sumOf { it.meta.size }, files.size, onProgress)
        val failed = mutableListOf<String>()
        var skipped = 0
        for (file in files) {
            ensureActive()
            val locked = pathOf(file.id)
            try {
                val home = homeOf(file.meta)
                val back = operator.receive(home, file.entry, ask, onChange) { part ->
                    Files.newInputStream(locked).use { input -> disk.openForWrite(part.toPath()).use { output -> VaultFormat.open(key.bytes, input).second.copyChecked(output) { ensureActive(); count.bytes(it, file.meta.name) } } }
                }
                if (back == null) skipped++ else Files.delete(locked)
            } catch (_: IOException) {
                failed += file.meta.name
            }
            count.fileDone(file.entry)
        }
        show()
        TransferOutcome.Finished(Summary(files.size - failed.size - skipped, skipped, failed))
    }

    /** For good. The screen has asked by now. Returns the names of those that are still there. */
    suspend fun delete(ids: List<String>): List<String> = work {
        val failed = filesOf(ids).filter { try { Files.deleteIfExists(pathOf(it.id)); false } catch (_: IOException) { true } }
        show()
        failed.map { it.meta.name }
    }

    /** The whole picture in memory, never on the disk. Null when it cannot be read. */
    suspend fun read(file: LockedFile): ByteArray? = withContext(Dispatchers.IO) {
        val key = master?.copyOf() ?: return@withContext null
        try { Files.newInputStream(pathOf(file.id)).use { VaultFormat.open(key, it).second.readWhole(file.meta.size) } } catch (_: IOException) { null }
    }

    /** A copy for another app, in a place that only utiefile can hand out. It is gone when the owner comes back. */
    suspend fun copyToView(file: LockedFile): FileEntry? = withContext(Dispatchers.IO) {
        val key = master?.copyOf() ?: return@withContext null
        if (file.meta.size > disk.freeBytes(dir)) return@withContext null
        val copy = viewDir.resolve(UUID.randomUUID().toString()).resolve(usableName(file.meta.name))
        try {
            copy.parentFile!!.mkdirs()
            Files.newInputStream(pathOf(file.id)).use { input -> copy.outputStream().use { output -> VaultFormat.open(key, input).second.copyChecked(output) { ensureActive() } } }
            FileEntry(copy.path, copy.name, false, file.meta.size, file.meta.modifiedAt)
        } catch (_: IOException) {
            copy.parentFile!!.deleteRecursively()
            null
        }
    }

    /** Also at the start of the process, in case it was killed while something was open. */
    fun clearViews() { viewDir.deleteRecursively() }

    /** One file with everything in it, still locked, and the password lock of today. */
    suspend fun backUp(targetDir: String, name: String, onProgress: (Progress) -> Unit, onChange: suspend (PathChange) -> Unit): TransferOutcome = withContext(Dispatchers.IO) {
        val files = lockedPaths()
        val total = files.sumOf { Files.size(it) }
        val target = Files.createDirectories(Paths.get(targetDir)) // a folder that is not there has no free space
        val free = disk.freeBytes(target)
        val need = total + ROOM_FOR_LISTS * (files.size + 1)
        if (need > free) return@withContext TransferOutcome.Rejected(TransferError.NoSpace(need - free))
        val count = Counter(total, files.size, onProgress)
        operator.receive(targetDir, FileEntry("", name, false, total, clockOfDay()), { ConflictChoice.KeepBoth }, onChange) { part ->
            ZipOutputStream(disk.openForWrite(part.toPath()).buffered(VaultFormat.PIECE)).use { zip ->
                zip.setLevel(Deflater.NO_COMPRESSION) // what is encrypted does not get smaller
                zip.putNextEntry(ZipEntry(LOCK_FILE))
                zip.write(Files.readAllBytes(lockFile))
                for (file in files) {
                    zip.putNextEntry(ZipEntry(file.fileName.toString()))
                    Files.newInputStream(file).use { it.copyChecked(zip) { read -> ensureActive(); count.bytes(read, name) } }
                    count.fileDone(null)
                }
            }
        }
        TransferOutcome.Finished(Summary(files.size, 0, emptyList()))
    }

    enum class RestoreCheck { Ready, WrongPassword, NotABackup,
        /** The backup is from another vault, and this phone's own is locked. */
        VaultIsLocked }

    /** Before the long work, so that a typing mistake shows at once. */
    suspend fun checkBackup(path: String, password: String): RestoreCheck = work {
        val lock = lockIn(path) ?: return@work RestoreCheck.NotABackup
        when {
            lock.open(password) == null -> RestoreCheck.WrongPassword
            exists(lockFile) && readLock()?.id != lock.id && master == null -> RestoreCheck.VaultIsLocked
            else -> RestoreCheck.Ready
        }
    }

    /** Files that are there already are left alone. Without a vault on this phone the one from the backup moves in, with its password. */
    suspend fun restore(key: VaultKey?, path: String, password: String, onProgress: (Progress) -> Unit): TransferOutcome = withContext(Dispatchers.IO) {
        val lock = lockIn(path) ?: return@withContext TransferOutcome.Rejected(TransferError.BrokenArchive)
        val theirs = lock.open(password) ?: return@withContext TransferOutcome.Rejected(TransferError.BrokenArchive)
        val isNew = !exists(lockFile)
        val ours = if (isNew || readLock()?.id == lock.id) theirs else key?.bytes ?: return@withContext TransferOutcome.Rejected(TransferError.WriteFailed)
        try {
            ZipFile(path).use { zip ->
                val all = zip.entries().toList().filter { FILE_NAME.matches(it.name) }
                val fresh = all.filterNot { exists(dir.resolve(it.name)) }
                val total = fresh.sumOf { it.size.coerceAtLeast(0) }
                val free = disk.freeBytes(Paths.get(phone()))
                if (total > free) return@withContext TransferOutcome.Rejected(TransferError.NoSpace(total - free))
                if (isNew) writeLock(lock) else prepareDir()
                val count = Counter(total, fresh.size, onProgress)
                var damaged = 0
                for (entry in fresh) {
                    ensureActive()
                    val target = dir.resolve(entry.name)
                    val part = disk.newPart(target)
                    try {
                        zip.getInputStream(entry).use { input ->
                            disk.openForWrite(part).use { output ->
                                // Taken apart and locked again in one go, which also proves that it is whole.
                                val (meta, content) = VaultFormat.open(theirs, input)
                                VaultFormat.lock(ours, meta, content, output) { ensureActive(); count.bytes(it, path.substringAfterLast('/')) }
                            }
                        }
                        disk.sync(part)
                        disk.rename(part, target)
                    } catch (_: IOException) {
                        damaged++
                    } finally {
                        Files.deleteIfExists(part)
                    }
                    count.fileDone(null)
                }
                work { if (master == null) openWith(ours) else show() }
                // Nothing of it could be read, so nothing of it is there.
                if (damaged > 0 && damaged == fresh.size) return@withContext TransferOutcome.Rejected(TransferError.BrokenArchive)
                TransferOutcome.Finished(Summary(fresh.size - damaged, all.size - fresh.size, List(damaged) { path.substringAfterLast('/') }))
            }
        } catch (_: ZipException) {
            TransferOutcome.Rejected(TransferError.BrokenArchive)
        }
    }

    private fun lockIn(path: String): PasswordLock? = try {
        ZipFile(path).use { zip -> zip.getEntry(LOCK_FILE)?.takeIf { it.size in 1..MAX_LOCK }?.let { entry -> PasswordLock.read(zip.getInputStream(entry).use { it.readBytes() }) } }
    } catch (_: IOException) {
        null
    }

    private suspend fun <T> work(act: suspend () -> T): T = withContext(Dispatchers.IO) { turn.withLock { act() } }

    private fun openWith(key: ByteArray) {
        master = key
        show()
    }

    private fun show() {
        val key = master?.copyOf() ?: return
        var damaged = 0
        val files = lockedPaths().mapNotNull { path ->
            try {
                LockedFile(path.fileName.toString().removeSuffix(FILE_SUFFIX), Files.newInputStream(path).use { VaultFormat.meta(key, it) })
            } catch (_: IOException) {
                damaged++
                null
            }
        }
        if (master != null) _state.value = VaultState.Open(files.sortedByDescending { it.meta.modifiedAt }, damaged, device.isSet && deviceFile.exists())
    }

    private fun lockedPaths(): List<Path> = dir.toFile().list().orEmpty().filter(FILE_NAME::matches).sorted().map(dir::resolve)
    private fun filesOf(ids: List<String>) = (_state.value as? VaultState.Open)?.files.orEmpty().filter { it.id in ids }
    private fun pathOf(id: String) = dir.resolve("$id$FILE_SUFFIX")

    private fun readLock(): PasswordLock? = try { PasswordLock.read(Files.readAllBytes(lockFile)) } catch (_: IOException) { null }

    /** All or nothing: without this file nobody opens the vault again. */
    private fun writeLock(lock: PasswordLock) {
        prepareDir()
        val part = disk.newPart(lockFile)
        try {
            disk.openForWrite(part).use { it.write(lock.write()) }
            disk.sync(part)
            Files.move(part, lockFile, ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(part)
        }
    }

    private fun prepareDir() {
        Files.createDirectories(dir)
        val hide = dir.resolve(".nomedia")
        if (!exists(hide)) Files.createFile(hide)
    }

    private fun forgetPhone() {
        deviceFile.delete()
        device.forget()
    }

    /** The place is only a text in the file; it must still be one where files may be put. */
    private fun homeOf(meta: LockedMeta): String {
        val home = Paths.get(meta.dir).normalize()
        val volume = disk.volumeOf(home)
        val inAndroid = volume != null && home != volume && volume.relativize(home).getName(0).toString().equals("Android", ignoreCase = true)
        if (volume != null && !inAndroid && !disk.isOwn(home) && !disk.isReadOnly(home)) try { return Files.createDirectories(home).toString() } catch (_: IOException) { /* then to Download */ }
        return Files.createDirectories(Paths.get(phone(), "Download")).toString()
    }

    /** Links are not followed, and what belongs to utiefile stays out. */
    private fun filesIn(source: Path): List<FileEntry> {
        val found = mutableListOf<FileEntry>()
        Files.walkFileTree(source, object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attributes: BasicFileAttributes): FileVisitResult {
                if (attributes.isRegularFile) found += entryOf(file)
                return FileVisitResult.CONTINUE
            }
            override fun visitFileFailed(file: Path, error: IOException) = FileVisitResult.CONTINUE
        })
        return found
    }

    private suspend fun removeEmptied(folder: Path, onChange: suspend (PathChange) -> Unit) {
        Files.walkFileTree(folder, object : SimpleFileVisitor<Path>() {
            override fun postVisitDirectory(dir: Path, error: IOException?): FileVisitResult {
                if (dir.toFile().list()?.isEmpty() == true) try { Files.delete(dir) } catch (_: IOException) { /* then it stays, empty */ }
                return FileVisitResult.CONTINUE
            }
            override fun visitFileFailed(file: Path, error: IOException) = FileVisitResult.CONTINUE
        })
        if (!exists(folder)) onChange(PathChange(folder.toString(), null))
    }

    private fun clockOfDay() = System.currentTimeMillis()

    private class Counter(private val total: Long, private val files: Int, private val onProgress: (Progress) -> Unit) {
        private var bytes = 0L
        private var done = 0
        private var start = 0L

        fun bytes(count: Int, name: String) {
            bytes += count
            onProgress(Progress(bytes.coerceAtMost(total), total, done, files, name))
        }

        /** A file that failed half way counts as whole, so that the bar ends where it should. */
        fun fileDone(file: FileEntry?) {
            done++
            if (file != null) { start += file.size; bytes = start }
            onProgress(Progress(bytes.coerceAtMost(total), total, done, files, file?.name.orEmpty()))
        }
    }

    /** Reads for the sake of reading. */
    private class Nowhere(private val check: () -> Unit) : OutputStream() {
        override fun write(b: Int) = Unit
        override fun write(b: ByteArray, off: Int, len: Int) = check()
    }

    private companion object {
        const val LOCK_FILE = "kunci.json"
        const val FILE_SUFFIX = ".utk"
        const val MAX_LOCK = 4_096L
        const val PATIENCE_MILLIS = 60_000L
        const val ROOM_FOR_LISTS = 512L
        /** Nothing else is ever read from the folder or from a backup, so no name can point outside. */
        val FILE_NAME = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.utk")
    }
}

private inline fun InputStream.copyChecked(output: OutputStream, onBytes: (Int) -> Unit) {
    val buffer = ByteArray(VaultFormat.PIECE)
    while (true) {
        val count = read(buffer)
        if (count < 0) return
        output.write(buffer, 0, count)
        onBytes(count)
    }
}
