package id.rak.app.data.cloud

import id.rak.app.data.db.TransferDao
import id.rak.app.data.db.TransferEntity
import id.rak.app.data.files.Ask
import id.rak.app.data.files.ConflictChoice
import id.rak.app.data.files.Disk
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.FileOperator
import id.rak.app.data.files.Hold
import id.rak.app.data.files.OperationKind
import id.rak.app.data.files.OperationManager
import id.rak.app.data.files.OperationSpec
import id.rak.app.data.files.PathChange
import id.rak.app.data.files.Progress
import id.rak.app.data.files.Summary
import id.rak.app.data.files.TransferError
import id.rak.app.data.files.TransferOutcome
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Paths
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Something that makes all the rest of a transfer pointless. */
class Rejection(val error: TransferError) : IOException()

/**
 * Uploads and downloads. Every file is a row in the database until it has arrived, so nothing gets lost when Android ends
 * utiefile. A broken connection is waited out; only a clear no from the server or the phone counts as failed.
 */
class TransferQueue(
    private val dao: TransferDao,
    private val operations: OperationManager,
    private val operator: FileOperator,
    private val disk: Disk,
    private val remotes: List<Remote>,
    /** Why transfers of this service have to wait right now, or null. */
    private val hold: (service: String, upload: Boolean) -> Flow<Hold?>,
    /** Returns when the owner has signed in again. */
    private val awaitSignIn: suspend () -> Unit,
    /** Called when something is added that may have to outlive this process. */
    private val onWaiting: () -> Unit = {},
) {
    private var resumed = false
    private val submitted = ConcurrentHashMap<Long, String>()

    /** [items] may be folders. They are safe in the database when this returns, whenever their turn comes. */
    suspend fun submit(service: String, spec: OperationSpec, items: List<TransferEntity>): Long {
        val batch = UUID.randomUUID().toString()
        dao.add(items.map { it.copy(batch = batch) })
        onWaiting()
        return start(service, spec, batch)
    }

    /** For something the owner is waiting for right now. It is not taken up again after a restart. */
    fun once(service: String, spec: OperationSpec, size: Long, act: suspend (onBytes: (Long) -> Unit) -> Unit): Long = operations.submit(spec) { _, onProgress, _ ->
        var shown = Progress(0, size, 0, 1, spec.targetName)
        val show = { progress: Progress -> shown = progress; onProgress(progress) }
        val patience = Waiting(hold(service, false)) { reason -> show(shown.copy(hold = reason)) }
        show(shown)
        patience.patiently { act { bytes -> show(shown.copy(bytes = bytes.coerceAtMost(size))) } }
        TransferOutcome.Finished(Summary(done = 1))
    }.also { submitted[it] = service }

    /** Goes on with what was left when utiefile was ended. Once per process. */
    suspend fun resume() {
        if (resumed) return
        resumed = true
        for ((batch, items) in dao.all().groupBy { it.batch }) {
            val first = items.first()
            val spec = OperationSpec(if (first.upload) OperationKind.Upload else OperationKind.Download, items.size, first.localPath, first.targetName)
            start(first.service, spec, batch)
        }
    }

    /** The owner has disconnected [service]. */
    suspend fun forget(service: String) {
        submitted.filterValues { it == service }.keys.forEach { operations.cancel(it) }
        dao.dropService(service)
    }

    private fun start(service: String, spec: OperationSpec, batch: String): Long = operations.submit(spec, onCancelled = { dao.dropBatch(batch) }) { ask, onProgress, onChange ->
        run(batch, service, spec.kind == OperationKind.Upload, ask, onProgress, onChange)
    }.also { submitted[it] = service }

    private suspend fun run(batch: String, service: String, upload: Boolean, ask: Ask, onProgress: (Progress) -> Unit, onChange: suspend (PathChange) -> Unit): TransferOutcome {
        val remote = remotes.first { it.service == service }
        var shown = Progress(0, 0, 0, 0, "")
        fun show(progress: Progress) { shown = progress; onProgress(progress) }
        val patience = Waiting(hold(service, upload)) { reason -> show(shown.copy(hold = reason)) }
        try {
            if (!upload) dao.of(batch).map { it.localPath }.toSet().forEach { makePlace(it, onChange) }
            while (true) {
                val closed = dao.of(batch).firstOrNull(remote::isClosed) ?: break
                val inside = patience.patiently { remote.open(closed, onChange) }
                dao.replace(closed.id, inside.map { it.copy(id = 0, batch = batch) })
            }
            val items = dao.of(batch)
            if (!upload) checkSpace(items)
            val total = items.sumOf { it.sizeBytes }
            var before = 0L
            var done = 0
            var already = 0
            var skipped = 0
            val failed = mutableListOf<String>()
            for ((index, item) in items.withIndex()) {
                val onBytes = { bytes: Long -> show(Progress((before + bytes).coerceAtMost(total), total, index, items.size, item.name)) }
                onBytes(0)
                try {
                    when (if (upload) send(remote, item, ask, patience, onBytes) else receive(remote, item, ask, patience, onBytes, onChange)) {
                        Sent.Done -> done++
                        Sent.Already -> already++
                        Sent.Skipped -> skipped++
                    }
                } catch (rejection: Rejection) {
                    throw rejection
                } catch (error: HttpFailure) {
                    if (error.reason == "storageQuotaExceeded") throw Rejection(TransferError.CloudFull)
                    failed += item.name
                } catch (_: IOException) {
                    failed += item.name
                }
                before += item.sizeBytes
                dao.drop(item.id)
            }
            return TransferOutcome.Finished(Summary(done, skipped, failed, already))
        } catch (rejection: Rejection) {
            dao.dropBatch(batch)
            return TransferOutcome.Rejected(rejection.error)
        } catch (error: Exception) { // cancelled by the owner, or a folder that cannot be opened or made; the end of the process does not come by here
            withContext(NonCancellable) { dao.dropBatch(batch) }
            throw error
        }
    }

    /** Some phones start without a Download folder. */
    private suspend fun makePlace(path: String, onChange: suspend (PathChange) -> Unit) {
        val place = Paths.get(path)
        if (disk.isReadOnly(place)) throw Rejection(TransferError.ReadOnly)
        if (Files.isDirectory(place)) return
        val parent = path.substringBeforeLast('/')
        if (disk.volumeOf(place) != place) makePlace(parent, onChange)
        operator.receiveFolder(parent, path.substringAfterLast('/'), onChange)
    }

    private fun checkSpace(items: List<TransferEntity>) = items.groupBy { disk.volumeOf(Paths.get(it.localPath)) }.forEach { (volume, there) ->
        val missing = there.sumOf { it.sizeBytes } - (volume?.let(disk::freeBytes) ?: return@forEach)
        if (missing > 0) throw Rejection(TransferError.NoSpace(missing))
    }

    private suspend fun send(remote: Remote, item: TransferEntity, ask: Ask, patience: Waiting, onBytes: (Long) -> Unit): Sent {
        val file = File(item.localPath)
        if (!file.isFile) throw LocalFailure(IOException("Gone"))
        // Changed since: what has arrived so far belongs to another file.
        if (file.length() != item.sizeBytes || file.lastModified() != item.modifiedAt) dao.setUploadUrl(item.id, null)
        var answer: ConflictChoice? = null
        val once: Ask = { conflict -> answer ?: ask(conflict).also { answer = it } }
        return patience.patiently { remote.send(dao.find(item.id) ?: item, file, once, onBytes) }
    }

    private suspend fun receive(remote: Remote, item: TransferEntity, ask: Ask, patience: Waiting, onBytes: (Long) -> Unit, onChange: suspend (PathChange) -> Unit): Sent {
        val incoming = FileEntry("", item.name, isDirectory = false, item.sizeBytes, item.modifiedAt)
        val path = operator.receive(item.localPath, incoming, ask, onChange) { part -> patience.patiently { remote.fetch(item, part, onBytes) } }
        return if (path == null) Sent.Skipped else Sent.Done
    }

    /** Runs network work that must not fail only because the network does. */
    private inner class Waiting(private val hold: Flow<Hold?>, private val show: (Hold?) -> Unit) {
        private var pause = FIRST_PAUSE

        suspend fun <T> patiently(act: suspend () -> T): T {
            while (true) {
                hold.first()?.let { reason ->
                    show(reason)
                    hold.first { now -> if (now != null) show(now); now == null }
                    show(null)
                }
                try {
                    return whileAllowed(act).also { pause = FIRST_PAUSE }
                } catch (_: NotNow) {
                    continue
                } catch (_: SignInNeeded) {
                    show(Hold.SignIn)
                    awaitSignIn()
                    show(null)
                    continue
                } catch (error: HttpFailure) {
                    if (!error.isPassing) throw error
                } catch (error: LocalFailure) {
                    throw error
                } catch (error: HostRefused) {
                    throw error
                } catch (error: Rejection) {
                    throw error
                } catch (error: BadAnswer) {
                    throw error
                } catch (_: IOException) {
                    // The line went dead. The next look at the network tells whether to wait for it.
                }
                if (hold.first() == null) {
                    show(Hold.Unreachable)
                    val changed = withTimeoutOrNull(pause) { hold.distinctUntilChanged().drop(1).first(); true }
                    pause = if (changed == true) FIRST_PAUSE else (pause * 2).coerceAtMost(LONGEST_PAUSE)
                    show(null)
                }
            }
        }

        /** Stops in the middle when the phone leaves the network that this may use. */
        private suspend fun <T> whileAllowed(act: suspend () -> T): T = coroutineScope {
            val work = async { act() }
            val watch = launch { hold.first { it != null }; work.cancel(NotNow()) }
            try { work.await() } finally { watch.cancel() }
        }
    }

    private class NotNow : CancellationException("Not on this network")

    private companion object {
        const val FIRST_PAUSE = 1_000L
        const val LONGEST_PAUSE = 60_000L
    }
}
