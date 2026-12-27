package id.rak.app.data.files

import java.io.IOException
import java.io.OutputStream
import java.nio.channels.FileChannel
import java.nio.file.FileAlreadyExistsException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributes
import java.util.UUID

const val TRASH_DIR = ".RakTrash"
/** Files that only a password or the phone's own lock opens (data/vault). */
const val VAULT_DIR = ".utiefile-terkunci"
/** Folders of utiefile itself. No list shows them and nothing but their owner touches them. */
val OWN_DIRS = setOf(TRASH_DIR, VAULT_DIR)

/** Whether [path] lies in one of [OWN_DIRS]. */
fun isOwn(path: String) = OWN_DIRS.any { "/$it/" in "$path/" }
private const val PARTS_DIR = "parts"
private const val PART_SUFFIX = ".rakpart"

/** The few low-level steps that everything in this package is built from. Open so that tests can make them fail. */
open class Disk(private val roots: () -> List<String>, private val readOnlyRoots: () -> List<String> = { emptyList() }) {

    fun volumes(): List<Path> = roots().map { Paths.get(it) }.filter { Files.isDirectory(it) }

    /** The storage root that holds [path], or null for a place utiefile has no business in. */
    fun volumeOf(path: Path): Path? = roots().map { Paths.get(it) }.filter { path.startsWith(it) }.maxByOrNull { it.nameCount }

    fun isReadOnly(path: Path): Boolean = readOnlyRoots().any { path.startsWith(it) }

    /** SECURITY §2: storage roots, Android's own folders and utiefile's own. Shared storage ignores case, so does this. */
    fun isProtected(path: Path): Boolean {
        val volume = volumeOf(path) ?: return true
        if (path == volume) return true
        return when (volume.relativize(path).toString().lowercase()) {
            "android", "android/data", "android/obb" -> true
            else -> isOwn(path)
        }
    }

    /** Also true for the vault: neither is a place for the owner's hands. */
    fun isOwn(path: Path): Boolean {
        val volume = volumeOf(path) ?: return false
        return path != volume && volume.relativize(path).getName(0).toString().let { name -> OWN_DIRS.any { it.equals(name, ignoreCase = true) } }
    }

    open fun freeBytes(path: Path): Long = path.toFile().usableSpace

    /** Never overwrites. Throws AtomicMoveNotSupportedException when [to] is on another volume. */
    @Throws(IOException::class)
    open fun rename(from: Path, to: Path) {
        // A change of capitals only finds the file itself under the new name.
        if (exists(to) && !Files.isSameFile(from, to)) throw FileAlreadyExistsException(to.toString())
        Files.move(from, to, StandardCopyOption.ATOMIC_MOVE)
    }

    @Throws(IOException::class)
    open fun openForWrite(path: Path): OutputStream = Files.newOutputStream(path, CREATE_NEW, WRITE)

    /** Waits until the content is really on the disk. */
    @Throws(IOException::class)
    fun sync(path: Path) = FileChannel.open(path, WRITE).use { it.force(true) }

    /** A place for a half-written file on the same volume as [target], out of the user's sight. */
    @Throws(IOException::class)
    fun newPart(target: Path): Path {
        val volume = volumeOf(target) ?: throw IOException("Not on a known volume")
        val parts = Files.createDirectories(trashOf(volume).resolve(PARTS_DIR))
        return parts.resolve("${UUID.randomUUID()}$PART_SUFFIX")
    }

    @Throws(IOException::class)
    fun trashOf(volume: Path): Path {
        val trash = Files.createDirectories(volume.resolve(TRASH_DIR))
        val hideFromGallery = trash.resolve(".nomedia")
        if (!exists(hideFromGallery)) Files.createFile(hideFromGallery)
        return trash
    }

    fun isPartsDir(path: Path) = path.fileName.toString() == PARTS_DIR

    /** Only while nothing is being copied, so at the start of the process. */
    fun clearParts() = volumes().forEach { volume ->
        val parts = volume.resolve(TRASH_DIR).resolve(PARTS_DIR)
        if (exists(parts)) try { deleteTree(parts) } catch (_: IOException) { /* next start tries again */ }
    }

    /** Links are removed, never followed. */
    @Throws(IOException::class)
    fun deleteTree(path: Path) {
        Files.walkFileTree(path, object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attributes: BasicFileAttributes) = FileVisitResult.CONTINUE.also { Files.delete(file) }
            override fun postVisitDirectory(dir: Path, error: IOException?): FileVisitResult {
                error?.let { throw it }
                Files.delete(dir)
                return FileVisitResult.CONTINUE
            }
        })
    }

    fun measure(paths: List<String>): Measure = paths.map { measure(Paths.get(it)) }.let { all -> Measure(all.sumOf { it.files }, all.sumOf { it.bytes }) }

    /** Files and bytes below [path], skipping what cannot be read. */
    fun measure(path: Path): Measure {
        var files = 0
        var bytes = 0L
        Files.walkFileTree(path, object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attributes: BasicFileAttributes): FileVisitResult {
                files++
                if (attributes.isRegularFile) bytes += attributes.size()
                return FileVisitResult.CONTINUE
            }
            override fun visitFileFailed(file: Path, error: IOException) = FileVisitResult.CONTINUE
            override fun postVisitDirectory(dir: Path, error: IOException?) = FileVisitResult.CONTINUE
        })
        return Measure(files, bytes)
    }
}

data class Measure(val files: Int, val bytes: Long)
