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
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.OperationKind
import id.rak.app.data.files.OperationSpec
import id.rak.app.data.files.PathChange
import id.rak.app.data.files.TransferError
import id.rak.app.data.prefs.CloudSettings
import java.io.File
import java.io.IOException
import java.net.URLConnection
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
    private val api: ImmichApi, private val settings: CloudSettings, private val version: suspend () -> ImmichVersion,
    /** The storage of the phone itself. */
    private val phone: () -> String,
) : Remote {
    override val service = IMMICH

    suspend fun upload(queue: TransferQueue, sources: List<FileEntry>): Long {
        val shots = sources.filter { it.isForImmich }
        val album = settings.immich.first().albumId
        return queue.submit(
            IMMICH, OperationSpec(OperationKind.Upload, shots.size, "immich:", "Immich"),
            shots.map { TransferEntity(service = IMMICH, upload = true, localPath = it.path, name = it.name, sizeBytes = it.size, modifiedAt = it.modifiedAt, remoteParent = album, targetName = "Immich") },
        )
    }

    /** The originals, into Pictures/Immich. */
    suspend fun download(queue: TransferQueue, shots: List<Shot>): Long {
        val folder = "${phone()}/$FOLDER"
        return queue.submit(
            IMMICH, OperationSpec(OperationKind.Download, shots.size, folder, FOLDER),
            shots.map { TransferEntity(service = IMMICH, upload = false, localPath = folder, name = "", sizeBytes = 0, modifiedAt = it.takenAt, remoteId = it.id, targetName = FOLDER) },
        )
    }

    /** The timeline does not tell how an original is called. */
    override fun isClosed(item: TransferEntity) = !item.upload && item.name.isEmpty()

    override suspend fun open(item: TransferEntity, onChange: suspend (PathChange) -> Unit): List<TransferEntity> = refusing {
        val original = api.original(item.remoteId.orEmpty())
        listOf(item.copy(name = original.name.ifBlank { item.remoteId.orEmpty() }, sizeBytes = original.size, modifiedAt = original.modifiedAt))
    }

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
        const val FOLDER = "Pictures/Immich"
    }
}
