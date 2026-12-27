package id.rak.app.data.files

import id.rak.app.data.db.RecentDao
import id.rak.app.data.db.RecentFileEntity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.IOException

/** What was opened in utiefile lately. Files that are gone stay in the list unseen, in case they come back from the Trash. */
class RecentFiles(private val dao: RecentDao, private val io: CoroutineDispatcher = Dispatchers.IO, private val now: () -> Long = System::currentTimeMillis) {
    private val looks = MutableStateFlow(0)

    val files: Flow<List<FileEntry>> = combine(dao.observe(), looks) { rows, _ ->
        rows.asSequence().mapNotNull { row -> try { entryOf(File(row.path).toPath()) } catch (_: IOException) { null } }.take(SHOWN).toList()
    }.distinctUntilChanged().flowOn(io)

    suspend fun opened(path: String) {
        dao.save(RecentFileEntity(path, now()))
        dao.trim(KEPT)
    }

    /** Another app may have deleted something meanwhile. */
    fun lookAgain() { looks.value++ }

    suspend fun onPathsChanged(changes: List<PathChange>) {
        for ((from, to) in changes) if (from != null && to != null) dao.move(from, to)
        lookAgain()
    }

    private companion object {
        const val SHOWN = 20
        const val KEPT = 100
    }
}
