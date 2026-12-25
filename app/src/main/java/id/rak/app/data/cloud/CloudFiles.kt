package id.rak.app.data.cloud

import id.rak.app.data.cloud.drive.DRIVE
import id.rak.app.data.cloud.drive.DriveApi
import id.rak.app.data.cloud.drive.DriveRepository
import id.rak.app.data.cloud.drive.DriveTransfers
import id.rak.app.data.cloud.drive.driveId
import id.rak.app.data.cloud.drive.nameOnPhone
import id.rak.app.data.cloud.immich.ImmichTransfers
import id.rak.app.data.cloud.immich.Shot
import id.rak.app.data.files.DeleteOutcome
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.NameOutcome
import id.rak.app.data.files.OperationKind
import id.rak.app.data.files.OperationSpec
import id.rak.app.data.files.RestoreOutcome
import id.rak.app.data.files.ViewCache
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the file screens can do beyond this phone. */
class CloudFiles(
    private val drive: DriveRepository, private val api: DriveApi, private val driveTransfers: DriveTransfers, private val immichTransfers: ImmichTransfers,
    private val queue: TransferQueue, private val copies: ViewCache, private val phone: () -> String,
) {
    suspend fun createFolder(parent: String, name: String): NameOutcome = drive.createFolder(parent, name)

    suspend fun rename(id: String, name: String): NameOutcome = drive.rename(id, name)

    /** Into Drive's bin. The ids of the outcome are what [restore] wants. */
    suspend fun trash(entries: List<FileEntry>): DeleteOutcome = drive.trash(entries)

    suspend fun restore(ids: List<String>): RestoreOutcome = drive.restore(ids)

    suspend fun nameOf(folder: String): String = drive.trail(folder).lastOrNull()?.second ?: "Google Drive"

    suspend fun upload(entries: List<FileEntry>, folder: String, folderName: String) { driveTransfers.upload(queue, entries.map { it.path }, folder, folderName) }

    suspend fun download(entries: List<FileEntry>, dir: String, dirName: String) { driveTransfers.download(queue, entries, dir, dirName) }

    /** To where every other app puts downloads. */
    suspend fun download(entries: List<FileEntry>) = download(entries, "${phone()}/$DOWNLOADS", DOWNLOADS)

    suspend fun uploadToImmich(entries: List<FileEntry>) { immichTransfers.upload(queue, entries) }

    suspend fun downloadFromImmich(shots: List<Shot>) { immichTransfers.download(queue, shots) }

    /** Fetches a file of Drive to show it in another app. [onReady] comes at once when it was fetched before. */
    fun view(entry: FileEntry, onReady: (File) -> Unit) {
        val id = entry.path.driveId ?: return
        val copy = copies.place(id, entry.modifiedAt, entry.nameOnPhone)
        if (copy.exists()) return onReady(copy)
        queue.once(DRIVE, OperationSpec(OperationKind.Open, 1, copy.path, entry.name), entry.size) { onBytes ->
            val kept = copies.fetch(copy, entry.size) { part -> api.download(drive.realId(id), entry.mimeType.orEmpty(), part, onBytes) }
            if (!kept) throw LocalFailure(IOException("Cannot keep the copy"))
            withContext(Dispatchers.Main) { onReady(copy) }
        }
    }

    suspend fun forgetCopies() = withContext(Dispatchers.IO) { copies.clear() }

    private companion object {
        const val DOWNLOADS = "Download"
    }
}
