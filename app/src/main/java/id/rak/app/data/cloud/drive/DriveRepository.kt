package id.rak.app.data.cloud.drive

import id.rak.app.data.cloud.Remote
import id.rak.app.data.cloud.Sent
import id.rak.app.data.cloud.TransferQueue
import id.rak.app.data.db.CloudDao
import id.rak.app.data.db.CloudEntryEntity
import id.rak.app.data.db.TransferDao
import id.rak.app.data.db.TransferEntity
import id.rak.app.data.files.Ask
import id.rak.app.data.files.Conflict
import id.rak.app.data.files.ConflictChoice
import id.rak.app.data.files.DeleteOutcome
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.FileOperator
import id.rak.app.data.files.NameError
import id.rak.app.data.files.NameOutcome
import id.rak.app.data.files.OperationKind
import id.rak.app.data.files.OperationSpec
import id.rak.app.data.files.PathChange
import id.rak.app.data.files.RestoreOutcome
import id.rak.app.data.files.checkName
import id.rak.app.data.files.freeName
import java.io.File
import java.io.IOException
import java.net.URLConnection
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

const val DRIVE = "drive"
const val DRIVE_ROOT = "root"
private const val SCHEME = "drive:"

/** Files in Drive use the same lists as files on the phone. Their path is "drive:" and the id. */
fun drivePath(id: String) = SCHEME + id

/** The id behind a [drivePath], or null for a file on the phone. */
val String.driveId: String? get() = if (startsWith(SCHEME)) removePrefix(SCHEME) else null

val FileEntry.isInDrive get() = path.startsWith(SCHEME)

/** Drive as folders and files, remembered so that it opens at once and also without internet. */
class DriveRepository(private val api: DriveApi, private val dao: CloudDao, private val now: () -> Long = System::currentTimeMillis) {

    /** What is known about [folder]. Empty as long as nobody has looked. */
    fun entries(folder: String): Flow<List<FileEntry>> = dao.observe(folder).map { all -> all.map { it.toEntry() } }

    /** When [folder] was last read to its end. Null for never. */
    fun fetchedAt(folder: String): Flow<Long?> = dao.observeFetched(folder)

    @Throws(IOException::class)
    suspend fun refresh(folder: String) {
        val at = now()
        api.list(realId(folder)) { page -> dao.put(page.map { it.toEntity(folder, at) }) }
        dao.finish(folder, at)
    }

    /** The paths of what was found, in Drive's order. See [these]. */
    @Throws(IOException::class)
    suspend fun search(text: String): List<String> {
        val at = now()
        // Remembered, because a folder that is opened from here should know its name. The parent stays what it is known by: the top has two ids.
        val found = api.search(text).map { it.toEntity(dao.entry(it.id)?.parentId ?: it.parents.firstOrNull().orEmpty(), at) }
        dao.put(found)
        return found.map { drivePath(it.id) }
    }

    /** What stands behind [paths] now. Follows a new name, and loses what is deleted. */
    fun these(paths: List<String>): Flow<List<FileEntry>> = dao.observeAll(paths.mapNotNull { it.driveId }).map { all ->
        val known = all.associateBy { drivePath(it.id) }
        paths.mapNotNull { known[it]?.toEntry() }
    }

    /** A shortcut is a thing of its own: it is renamed and deleted itself, but what is in it lies elsewhere. */
    suspend fun realId(id: String): String = dao.entry(id)?.targetId ?: id

    /** The folders from the top down to [folder], as far as they are known. */
    suspend fun trail(folder: String): List<Pair<String, String>> {
        val steps = ArrayDeque<Pair<String, String>>()
        var id = folder
        while (id != DRIVE_ROOT && steps.none { it.first == id }) {
            val entry = dao.entry(id) ?: break
            steps.addFirst(id to entry.name)
            id = entry.parentId
        }
        return steps
    }

    suspend fun createFolder(parent: String, name: String): NameOutcome = naming(parent, name) { clean ->
        makeFolder(parent, clean)
    }

    @Throws(IOException::class)
    suspend fun makeFolder(parent: String, name: String): String = api.createFolder(realId(parent), name).also { put(it, parent) }.id

    suspend fun rename(id: String, name: String): NameOutcome {
        val parent = dao.entry(id)?.parentId ?: return NameOutcome.Failed(NameError.Failed)
        return naming(parent, name, except = id) { clean -> api.rename(id, clean).also { put(it, parent) }.id }
    }

    /** Into Drive's own bin. */
    suspend fun trash(entries: List<FileEntry>): DeleteOutcome {
        val (gone, left) = entries.partition { entry -> trying { change(entry.path, inBin = true) } }
        return DeleteOutcome(gone.map { it.path }, left.map { it.name })
    }

    /** Out of the bin again. [paths] are the ids of [trash]. */
    suspend fun restore(paths: List<String>): RestoreOutcome {
        val (back, left) = paths.partition { path -> trying { change(path, inBin = false) } }
        return RestoreOutcome(back, left.map { binned[it.driveId]?.name.orEmpty() })
    }

    /** What went into the bin since utiefile was started, to put it back in its place. */
    private val binned = ConcurrentHashMap<String, CloudEntryEntity>()

    private suspend fun change(path: String, inBin: Boolean) {
        val id = path.driveId ?: return
        api.setTrashed(id, inBin)
        if (inBin) {
            dao.entry(id)?.let { binned[id] = it }
            dao.drop(listOf(id))
        } else {
            binned.remove(id)?.let { dao.put(listOf(it)) }
        }
    }

    private suspend fun trying(act: suspend () -> Unit): Boolean = try { act(); true } catch (_: IOException) { false }

    suspend fun put(file: DriveFile, parent: String) = dao.put(listOf(file.toEntity(parent, now())))

    suspend fun forget() = dao.clear()

    /** Drive itself allows two files of one name. On the way back to a phone that would only make trouble. */
    private suspend fun naming(parent: String, name: String, except: String? = null, act: suspend (String) -> String): NameOutcome {
        checkName(name)?.let { return NameOutcome.Failed(it) }
        val clean = name.trim()
        if (dao.observe(parent).first().any { it.name == clean && it.id != except }) return NameOutcome.Failed(NameError.Taken)
        return try { NameOutcome.Done(drivePath(act(clean))) } catch (_: IOException) { NameOutcome.Failed(NameError.Failed) }
    }

    private fun DriveFile.toEntity(parent: String, at: Long) = CloudEntryEntity(id, parent, name, realType, shortcutDetails?.targetId, size?.toLongOrNull(), modifiedAt, at)
}

internal fun CloudEntryEntity.toEntry() = FileEntry(
    path = drivePath(id), name = name, isDirectory = mimeType == FOLDER_TYPE, size = if (isGoogleDocument(mimeType)) 0 else sizeBytes ?: 0,
    modifiedAt = modifiedAt, mimeType = mimeType,
)

/** The name a file of Drive gets on the phone. */
val FileEntry.nameOnPhone get() = if (mimeType != null && isGoogleDocument(mimeType)) "$name.pdf" else name

/** Moves files between the phone and Drive. */
class DriveTransfers(
    private val api: DriveApi, private val repository: DriveRepository, private val files: CloudDao, private val dao: TransferDao, private val operator: FileOperator,
) : Remote {
    override val service = DRIVE

    /** Folders whose names were read for this batch, so that what is taken is known. */
    private val read = ConcurrentHashMap.newKeySet<Pair<String, String>>()

    /** [sources] may be folders. */
    suspend fun upload(queue: TransferQueue, sources: List<String>, folder: String, folderName: String): Long {
        val items = withContext(Dispatchers.IO) { sources.map { upload(File(it), folder, folderName) } }
        return queue.submit(DRIVE, OperationSpec(OperationKind.Upload, sources.size, drivePath(folder), folderName), items)
    }

    suspend fun download(queue: TransferQueue, entries: List<FileEntry>, dir: String, dirName: String): Long =
        queue.submit(DRIVE, OperationSpec(OperationKind.Download, entries.size, dir, dirName), entries.map { download(it, dir, dirName) })

    private fun upload(file: File, parent: String, targetName: String) = TransferEntity(
        service = DRIVE, upload = true, localPath = file.path, name = file.name, sizeBytes = if (file.isDirectory) 0 else file.length(), modifiedAt = file.lastModified(),
        remoteParent = parent, mimeType = FOLDER_TYPE.takeIf { file.isDirectory }, targetName = targetName,
    )

    private suspend fun download(entry: FileEntry, dir: String, targetName: String): TransferEntity {
        val id = entry.path.driveId.orEmpty()
        return TransferEntity(
            service = DRIVE, upload = false, localPath = dir, name = entry.nameOnPhone, sizeBytes = entry.size, modifiedAt = entry.modifiedAt,
            remoteId = if (entry.isDirectory) id else repository.realId(id), mimeType = if (entry.isDirectory) FOLDER_TYPE else entry.mimeType, targetName = targetName,
        )
    }

    override fun isClosed(item: TransferEntity) = item.mimeType == FOLDER_TYPE

    override suspend fun open(item: TransferEntity, onChange: suspend (PathChange) -> Unit): List<TransferEntity> {
        if (!item.upload) {
            val id = item.remoteId.orEmpty()
            repository.refresh(id)
            val folder = operator.receiveFolder(item.localPath, item.name, onChange)
            return repository.entries(id).first().map { download(it, folder, item.targetName) }
        }
        val parent = item.remoteParent ?: DRIVE_ROOT
        readNames(item.batch, parent)
        val known = files.observe(parent).first().firstOrNull { it.name == item.name && it.mimeType == FOLDER_TYPE }
        val id = known?.id ?: repository.makeFolder(parent, item.name)
        return withContext(Dispatchers.IO) { File(item.localPath).listFiles().orEmpty().sortedBy { it.name }.map { upload(it, id, item.targetName) } }
    }

    private suspend fun readNames(batch: String, folder: String) {
        if (batch to folder in read) return
        repository.refresh(folder)
        read += batch to folder
    }

    override suspend fun send(item: TransferEntity, file: File, ask: Ask, onBytes: (Long) -> Unit): Sent {
        val parent = item.remoteParent ?: DRIVE_ROOT
        val type = URLConnection.guessContentTypeFromName(item.name) ?: "application/octet-stream"
        var address = item.uploadUrl
        val fresh = address == null
        if (address == null) {
            readNames(item.batch, parent)
            val siblings = files.observe(parent).first()
            val existing = siblings.firstOrNull { it.name == item.name && it.mimeType != FOLDER_TYPE && !isGoogleDocument(it.mimeType) && it.targetId == null }
            val choice = existing?.let { ask(Conflict(FileEntry(file.path, item.name, false, item.sizeBytes, item.modifiedAt), it.toEntry())) } ?: ConflictChoice.KeepBoth
            if (choice == ConflictChoice.Skip) return Sent.Skipped
            val names = siblings.mapTo(HashSet()) { it.name }
            val replaces = existing?.id?.takeIf { choice == ConflictChoice.Replace } // Drive keeps the old content as an earlier version
            address = api.startUpload(file, freeName(item.name, isDirectory = false) { it in names }, repository.realId(parent), type, replaces)
            dao.setUploadUrl(item.id, address)
        }
        val arrived = api.upload(address, file, type, fresh, onBytes)
        if (arrived == null) { // the address is only good for a week
            dao.setUploadUrl(item.id, null)
            return send(item.copy(uploadUrl = null), file, ask, onBytes)
        }
        repository.put(arrived, parent)
        return Sent.Done
    }

    override suspend fun fetch(item: TransferEntity, part: File, onBytes: (Long) -> Unit) =
        api.download(item.remoteId.orEmpty(), item.mimeType.orEmpty(), part, onBytes)
}
