package id.rak.app.data.files

import id.rak.app.data.db.TrashDao
import id.rak.app.data.db.TrashEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.UUID

const val TRASH_DAYS = 30
private const val TRASH_MILLIS = TRASH_DAYS * 24L * 60 * 60 * 1000

/**
 * Deleted files wait in `<volume>/.RakTrash/<id>/<name>`. The record is written before the file moves and removed after
 * it left, so a crash in between can lose a record at worst, never a file: [cleanUp] adopts files without a record.
 */
class TrashRepository(
    private val dao: TrashDao,
    private val disk: Disk,
    private val publish: suspend (List<PathChange>) -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()

    val entries: Flow<List<TrashEntity>> = dao.observe()

    suspend fun moveToTrash(paths: List<String>): DeleteOutcome = guarded { gone ->
        val ids = mutableListOf<String>()
        val failed = mutableListOf<String>()
        for (path in paths) {
            val file = Paths.get(path)
            val id = if (disk.isProtected(file)) null else put(file)
            if (id == null) {
                failed += file.fileName.toString()
            } else {
                ids += id
                gone += PathChange(path, null)
            }
        }
        DeleteOutcome(ids, failed)
    }

    /** Back to where it was, next to anything that took its name in the meantime. */
    suspend fun restore(ids: List<String>): RestoreOutcome = guarded { back ->
        val restored = mutableListOf<String>()
        val failed = mutableListOf<String>()
        for (id in ids) {
            val entry = dao.find(id) ?: continue
            val original = Paths.get(entry.originalPath)
            val name = original.fileName.toString()
            try {
                Files.createDirectories(original.parent)
                val target = freeName(original.parent, name, entry.isDirectory)
                disk.rename(entry.location(), target)
                Files.deleteIfExists(entry.folder())
                dao.remove(id)
                restored += target.toString()
                back += PathChange(null, target.toString())
            } catch (_: IOException) {
                failed += name
            }
        }
        RestoreOutcome(restored, failed)
    }

    /** The only way anything is ever deleted for good. Returns the names that could not be deleted. */
    suspend fun deleteForever(ids: List<String>): List<String> = guarded { ids.mapNotNull { id -> dao.find(id)?.let { erase(it) } } }

    /** Matches the records with what is really there and removes what has waited for 30 days. */
    suspend fun cleanUp() = guarded {
        val volumes = disk.volumes()
        val records = dao.all()
        for (record in records) if (Paths.get(record.volumeRoot) in volumes && !exists(record.location())) dao.remove(record.id)
        val known = records.map { it.id }.toSet()
        for (volume in volumes) adoptStrays(volume, known)
        for (record in dao.all()) if (Paths.get(record.volumeRoot) in volumes && now() - record.deletedAt > TRASH_MILLIS) erase(record)
    }

    private suspend fun put(file: Path): String? {
        if (!exists(file)) return null
        val volume = disk.volumeOf(file) ?: return null
        val id = UUID.randomUUID().toString()
        val isDirectory = Files.isDirectory(file, java.nio.file.LinkOption.NOFOLLOW_LINKS)
        dao.add(TrashEntity(id, file.toString(), volume.toString(), disk.measure(file).bytes, isDirectory, now()))
        var folder: Path? = null
        try {
            folder = Files.createDirectory(disk.trashOf(volume).resolve(id))
            disk.rename(file, folder.resolve(file.fileName))
            return id
        } catch (_: IOException) {
            try { folder?.let(Files::deleteIfExists) } catch (_: IOException) { /* an empty folder does no harm */ }
            dao.remove(id)
            return null
        }
    }

    private suspend fun erase(record: TrashEntity): String? = try {
        if (exists(record.folder())) disk.deleteTree(record.folder())
        dao.remove(record.id)
        null
    } catch (_: IOException) {
        record.name
    }

    private suspend fun adoptStrays(volume: Path, known: Set<String>) {
        val trash = volume.resolve(TRASH_DIR).toFile()
        for (folder in trash.listFiles().orEmpty()) {
            if (!folder.isDirectory || folder.name in known || disk.isPartsDir(folder.toPath())) continue
            val file = folder.listFiles()?.firstOrNull()
            if (file == null) { folder.delete(); continue }
            val size = disk.measure(file.toPath()).bytes
            dao.add(TrashEntity(folder.name, volume.resolve(file.name).toString(), volume.toString(), size, file.isDirectory, now()))
        }
    }

    /** One change at a time, and never half of one because the screen was closed. */
    private suspend fun <T> guarded(block: suspend (changes: MutableList<PathChange>) -> T): T = withContext(Dispatchers.IO) {
        val changes = mutableListOf<PathChange>()
        lock.withLock { withContext(NonCancellable) { block(changes) } }.also {
            if (changes.isNotEmpty()) withContext(NonCancellable) { publish(changes) }
        }
    }
}

val TrashEntity.name: String get() = originalPath.substringAfterLast('/')
internal fun TrashEntity.folder(): Path = Paths.get(volumeRoot, TRASH_DIR, id)
internal fun TrashEntity.location(): Path = folder().resolve(name)
