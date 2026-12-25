package id.rak.app.data.files

import id.rak.app.data.db.TrashDao
import id.rak.app.data.db.TrashEntity
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.io.OutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path

class FakeTrashDao : TrashDao {
    val rows = MutableStateFlow(emptyList<TrashEntity>())
    override fun observe() = rows
    override suspend fun all() = rows.value
    override suspend fun find(id: String) = rows.value.firstOrNull { it.id == id }
    override suspend fun add(entry: TrashEntity) { rows.value += entry }
    override suspend fun remove(id: String) { rows.value = rows.value.filterNot { it.id == id } }
}

/** Two "volumes" on one real disk. Renames between them are refused, as between phone memory and an SD card. */
class FakeDisk(private val roots: List<Path>) : Disk({ roots.map { it.toString() } }) {
    var free = Long.MAX_VALUE
    /** Writing fails after this many bytes, like a card that is pulled out or full. */
    var failAfter = Long.MAX_VALUE
    var onWrite: (total: Long) -> Unit = {}
    var refuseRenameTo: Path? = null
    private var written = 0L

    override fun freeBytes(path: Path) = free

    override fun rename(from: Path, to: Path) {
        if (to == refuseRenameTo) throw IOException("rename refused")
        if (volumeOf(from) != volumeOf(to)) throw AtomicMoveNotSupportedException(from.toString(), to.toString(), "EXDEV")
        super.rename(from, to)
    }

    override fun openForWrite(path: Path): OutputStream {
        val real = super.openForWrite(path)
        return object : OutputStream() {
            override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
            override fun write(b: ByteArray, off: Int, len: Int) {
                if (written + len > failAfter) throw IOException("write failed")
                real.write(b, off, len)
                written += len
                onWrite(written)
            }
            override fun close() = real.close()
        }
    }
}

class FileFixture(folder: TemporaryFolder, var now: Long = 1_800_000_000_000) {
    val phone: Path = folder.root.toPath().resolve("phone").also { Files.createDirectory(it) }
    val card: Path = folder.root.toPath().resolve("card").also { Files.createDirectory(it) }
    val disk = FakeDisk(listOf(phone, card))
    val rows = FakeTrashDao()
    val trash = TrashRepository(rows, disk, now = { now })
    val operator = FileOperator(disk, trash)

    fun file(path: Path, text: String): Path {
        Files.createDirectories(path.parent)
        return Files.write(path, text.toByteArray())
    }

    /** Relative paths of all user-visible files with their text; folders end with a slash. */
    fun tree(root: Path): Map<String, String> = Files.walk(root).use { all ->
        all.filter { it != root && !it.startsWith(root.resolve(".RakTrash")) }.toList().associate {
            val name = root.relativize(it).toString()
            if (Files.isDirectory(it)) "$name/" to "" else name to String(Files.readAllBytes(it))
        }
    }

    /** Anything half written, wherever it is. */
    fun leftovers(): List<Path> = listOf(phone, card).flatMap { root ->
        Files.walk(root).use { all -> all.filter { it.toString().endsWith(".rakpart") }.toList() }
    }
}
