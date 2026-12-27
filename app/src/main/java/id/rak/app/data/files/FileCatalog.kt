package id.rak.app.data.files

import id.rak.app.core.signalsIn
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineStart
import java.io.File
import java.io.IOException

/** A list of all files that is quick to get but may lag behind the disk. */
interface FileIndex {
    /** Null when it cannot be read. */
    fun read(): List<FileEntry>?

    /** Emits whenever something in the index changed. Listens from the moment it is collected. */
    val changes: Flow<Unit>
}

/** Every file and folder at one moment, without utiefile's Trash. Not a data class: comparing 50,000 entries takes time. */
class Catalog(val entries: List<FileEntry>)

/**
 * All files on the phone and its cards, for the shelf, the search and the lists by kind. The answer of the index comes
 * first, then a walk through the folders adds what the index does not know. Held in memory only while someone looks.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class FileCatalog(
    private val index: FileIndex,
    private val disk: Disk,
    scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val quietMillis: Long = 1_000,
) {
    private val ownChanges = MutableSharedFlow<List<PathChange>>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.SUSPEND)

    /** Null until the first answer. */
    val state: StateFlow<Catalog?> = load().flowOn(io).stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MILLIS, replayExpirationMillis = 0), null)

    /** Everything utiefile does to a file is told here, so that lists follow without waiting for Android's scanner. */
    suspend fun onPathsChanged(changes: List<PathChange>) = ownChanges.emit(changes)

    private sealed interface Event {
        data class Changed(val paths: List<String>) : Event
        data object Index : Event
        data class Walked(val entries: List<FileEntry>) : Event
    }

    private fun load(): Flow<Catalog> = channelFlow {
        val events = Channel<Event>(Channel.UNLIMITED)
        // Both listen before anything is read, so nothing that happens meanwhile is missed.
        launch(start = CoroutineStart.UNDISPATCHED) { ownChanges.collect { changes -> events.send(Event.Changed(changes.flatMap { listOfNotNull(it.from, it.to) }.distinct())) } }
        val indexed = index.changes.signalsIn(this)
        launch { indexed.debounce(quietMillis).collect { events.send(Event.Index) } }

        var known = index.read().orEmpty()
        if (known.isNotEmpty()) send(Catalog(known))
        launch { events.send(Event.Walked(walk(known))) }

        var current = known
        var onlyOnDisk = emptyList<FileEntry>()
        var onlyInIndex = emptySet<String>()
        // The index and the walk may both have looked before utiefile changed something. Until they catch up, the disk decides.
        val touched = ArrayDeque<Pair<Long, String>>()
        var walking = true

        for (event in events) {
            val now = System.nanoTime() / 1_000_000
            when (event) {
                is Event.Changed -> {
                    event.paths.forEach { touched.addLast(now to it) }
                    current = current.lookAgainAt(event.paths)
                }
                is Event.Walked -> {
                    val before = known.mapTo(HashSet()) { it.path }
                    val seen = event.entries.mapTo(HashSet()) { it.path }
                    onlyOnDisk = event.entries.filter { it.path !in before }
                    onlyInIndex = before - seen
                    walking = false
                    current = event.entries.lookAgainAt(touched.map { it.second })
                }
                Event.Index -> {
                    known = index.read() ?: continue
                    val listed = known.mapTo(HashSet()) { it.path }
                    val extra = onlyOnDisk.filter { it.path !in listed && File(it.path).exists() }
                    val real = if (onlyInIndex.isEmpty()) known else known.filter { it.path !in onlyInIndex || File(it.path).exists() }
                    current = (real + extra).lookAgainAt(touched.map { it.second })
                }
            }
            if (!walking) while (touched.isNotEmpty() && now - touched.first().first > SCANNER_MILLIS) touched.removeFirst()
            send(Catalog(current))
        }
    }

    /** Replaces everything at and below [paths] by what the disk holds there now. */
    private suspend fun List<FileEntry>.lookAgainAt(paths: Collection<String>): List<FileEntry> {
        val all = paths.toSet()
        val tops = all.filter { path -> all.none { path.startsWith("$it/") } }
        if (tops.isEmpty()) return this
        val found = mutableListOf<FileEntry>()
        val folders = mutableSetOf<String>()
        for (top in tops) {
            if ("/$TRASH_DIR/" in "$top/") continue
            val entry = stat(top) ?: continue
            found += entry
            if (entry.isDirectory) descend(File(top), emptyMap(), found)
            // The folder above may be new as well.
            generateSequence(File(top).parentFile) { it.parentFile }.takeWhile { folder -> disk.volumes().any { folder.toPath() != it && folder.toPath().startsWith(it) } }.forEach { folders += it.path }
        }
        val kept = filterNot { entry -> tops.any { entry.path == it || entry.path.startsWith("$it/") } }
        if (folders.isNotEmpty()) kept.forEach { folders -= it.path }
        return kept + found + folders.mapNotNull(::stat)
    }

    /** Only asks the disk about files that are not in [known], which makes it many times quicker than reading every file. */
    private suspend fun walk(known: List<FileEntry>): List<FileEntry> {
        val byPath = known.associateByTo(HashMap(known.size * 2)) { it.path }
        val found = ArrayList<FileEntry>(known.size)
        for (volume in disk.volumes()) descend(volume.toFile(), byPath, found)
        return found
    }

    private suspend fun descend(start: File, known: Map<String, FileEntry>, found: MutableList<FileEntry>) {
        val waiting = ArrayDeque(listOf(start))
        while (waiting.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val folder = waiting.removeLast()
            for (name in folder.list() ?: continue) {
                if (name == TRASH_DIR) continue
                val file = File(folder, name)
                val entry = known[file.path] ?: stat(file.path) ?: continue
                found += entry
                if (entry.isDirectory) waiting.addLast(file)
            }
        }
    }

    private fun stat(path: String): FileEntry? = try { entryOf(File(path).toPath()) } catch (_: IOException) { null }

    private companion object {
        const val KEEP_MILLIS = 30_000L
        const val SCANNER_MILLIS = 15_000L
    }
}
