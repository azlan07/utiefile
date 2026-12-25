package id.rak.app.data.cloud.immich

import id.rak.app.core.FileKind
import id.rak.app.data.cloud.HttpFailure
import id.rak.app.data.cloud.LocalFailure
import id.rak.app.data.cloud.Rejection
import id.rak.app.data.cloud.Remote
import id.rak.app.data.cloud.Sent
import id.rak.app.data.cloud.TransferQueue
import id.rak.app.data.db.TransferEntity
import id.rak.app.data.files.Ask
import id.rak.app.data.files.Disk
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.FileOperator
import id.rak.app.data.files.OperationKind
import id.rak.app.data.files.OperationSpec
import id.rak.app.data.files.PathChange
import id.rak.app.data.files.TransferError
import id.rak.app.data.prefs.CloudSettings
import java.io.File
import java.io.IOException
import java.net.URLConnection
import java.nio.file.Paths
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

const val IMMICH = "immich"

/** What Immich takes. */
val FileEntry.isForImmich get() = !isDirectory && (kind == FileKind.Photo || kind == FileKind.Video)

/** Photos and videos between the phone and Immich. */
class ImmichTransfers(
    private val api: ImmichApi, private val settings: CloudSettings, private val version: suspend () -> ImmichVersion, private val operator: FileOperator, private val disk: Disk,
    /** The storage of the phone itself. */
    private val phone: () -> String,
) : Remote {
    override val service = IMMICH

    fun upload(queue: TransferQueue, sources: List<FileEntry>) {
        val shots = sources.filter { it.isForImmich }
        queue.submit(IMMICH, OperationSpec(OperationKind.Upload, shots.size, "immich:", "Immich")) { batch, _ ->
            val album = settings.immich.first().albumId
            shots.map {
                TransferEntity(
                    batch = batch, service = IMMICH, upload = true, localPath = it.path, name = it.name, sizeBytes = it.size, modifiedAt = it.modifiedAt, remoteParent = album, targetName = "Immich",
                )
            }
        }
    }

    /** The originals, into Pictures/Immich. */
    fun download(queue: TransferQueue, shots: List<Shot>) {
        val pictures = "${phone()}/Pictures"
        queue.submit(IMMICH, OperationSpec(OperationKind.Download, shots.size, "$pictures/$FOLDER", FOLDER)) { batch, onChange ->
            val originals = shots.map { shot -> shot to patiently { refusing { api.original(shot.id) } } }
            val missing = originals.sumOf { (_, original) -> original.size } - disk.freeBytes(Paths.get(phone()))
            if (missing > 0) throw Rejection(TransferError.NoSpace(missing))
            val folder = place(pictures, onChange)
            originals.map { (shot, original) ->
                TransferEntity(
                    batch = batch, service = IMMICH, upload = false, localPath = folder, name = original.name, sizeBytes = original.size, modifiedAt = original.modifiedAt,
                    remoteId = shot.id, targetName = FOLDER,
                )
            }
        }
    }

    private suspend fun place(pictures: String, onChange: suspend (PathChange) -> Unit): String =
        operator.receiveFolder(operator.receiveFolder(phone(), pictures.substringAfterLast('/'), onChange), FOLDER, onChange)

    override suspend fun send(item: TransferEntity, file: File, ask: Ask, onBytes: (Long) -> Unit): Sent = refusing {
        val checksum = sha1(file)
        val known = api.find(checksum)
        val sent = if (known != null) known to false else {
            val type = URLConnection.guessContentTypeFromName(item.name) ?: "application/octet-stream"
            api.upload(file, item.name, type, item.modifiedAt, checksum, version().major, onBytes).let { it.id to it.isNew }
        }
        item.remoteParent?.let { album ->
            // The album may be gone by now. The photo is in the timeline, and that is what counts.
            try { api.addToAlbum(album, sent.first) } catch (failure: HttpFailure) { if (failure.isPassing) throw failure }
        }
        if (sent.second) Sent.Done else Sent.Already
    }

    override suspend fun fetch(item: TransferEntity, part: File, onBytes: (Long) -> Unit) = refusing { api.download(item.remoteId.orEmpty(), part, onBytes) }

    /** A key that is no good stops everything at once instead of failing file by file. */
    private suspend fun <T> refusing(act: suspend () -> T): T = try {
        act()
    } catch (failure: ImmichFailure) {
        throw when (val trouble = failure.trouble) {
            ImmichTrouble.KeyRefused -> Rejection(TransferError.KeyRefused)
            is ImmichTrouble.MissingPermission -> Rejection(TransferError.MissingPermission(trouble.name))
            else -> failure
        }
    }

    private suspend fun sha1(file: File): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-1")
        try {
            file.inputStream().use { input ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
        } catch (error: IOException) {
            throw LocalFailure(error)
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val FOLDER = "Immich"
    }
}
