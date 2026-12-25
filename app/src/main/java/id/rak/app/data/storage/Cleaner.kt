package id.rak.app.data.storage

import id.rak.app.data.files.Catalog
import id.rak.app.data.files.FileEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/** How far the search for duplicates is. */
sealed interface Scan {
    data object Idle : Scan
    /** [read] counts looks into files, not files: the same one may be read twice. */
    data class Running(val read: Int) : Scan
    data object Done : Scan
}

/** What could be cleaned up, kept in step with the files. The slow part only runs when asked and can be stopped. */
class Cleaner(private val catalog: Flow<Catalog?>, private val scanner: JunkScanner, private val scope: CoroutineScope) {
    private val found = MutableStateFlow<List<List<FileEntry>>?>(null)
    private val _scan = MutableStateFlow<Scan>(Scan.Idle)
    val scan: StateFlow<Scan> = _scan.asStateFlow()
    private var job: Job? = null

    /** Null until the files are known. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val report: Flow<JunkReport?> = combine(
        catalog.mapLatest { files -> files?.let { it to scanner.quick(it.entries) } }, found,
    ) { quick, groups ->
        quick?.let { (files, report) -> report.copy(duplicates = groups?.stillIn(files)) }
    }.flowOn(Dispatchers.Default)

    fun start() {
        if (job?.isActive == true) return
        val before = job
        job = scope.launch(Dispatchers.Default) {
            before?.join() // it may still be on its way out
            _scan.value = Scan.Running(0)
            var read = 0
            try {
                val files = catalog.filterNotNull().first()
                found.value = scanner.duplicates(files.entries) { if (++read % 10 == 0) _scan.value = Scan.Running(read) }
                _scan.value = Scan.Done
            } finally {
                if (_scan.value != Scan.Done) _scan.value = Scan.Idle
            }
        }
    }

    fun stop() { job?.cancel() }

    /** The last look before duplicates go to the Trash: only files that did not change since the scan, and only while their group keeps a copy. */
    suspend fun confirmed(selected: Set<String>): List<FileEntry> = withContext(Dispatchers.IO) {
        found.value.orEmpty().flatMap { group ->
            val (going, staying) = group.partition { it.path in selected }
            if (staying.any(::untouched)) going.filter(::untouched) else emptyList()
        }
    }

    /** Android's index only knows whole seconds. */
    private fun untouched(file: FileEntry) = File(file.path).let { it.length() == file.size && abs(it.lastModified() - file.modifiedAt) < 2_000 }

    /** A file that is gone or was changed since is no longer known to be a duplicate. */
    private fun List<List<FileEntry>>.stillIn(files: Catalog): List<List<FileEntry>> {
        val wanted = flatten().mapTo(HashSet()) { it.path }
        val now = files.entries.filter { it.path in wanted }.associateBy { it.path }
        return map { group -> group.filter { old -> now[old.path].let { it != null && it.size == old.size && it.modifiedAt == old.modifiedAt } } }.filter { it.size > 1 }
    }
}
