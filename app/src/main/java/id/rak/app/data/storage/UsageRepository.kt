package id.rak.app.data.storage

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import id.rak.app.core.FileKind
import id.rak.app.data.db.TrashEntity
import id.rak.app.data.files.Catalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/** What fills the phone's own memory. Counting takes a moment, so the last result is kept for the next start. */
class UsageRepository(catalog: Flow<Catalog?>, trash: Flow<List<TrashEntity>>, private val store: DataStore<Preferences>, private val root: String) {

    private val counted = combine(catalog.filterNotNull(), trash) { files, deleted ->
        readableOf(files.entries, root, deleted.filter { it.volumeRoot == root }.sumOf { it.sizeBytes })
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    /** Bytes per kind as utiefile can read them, see [usageOf]. First what was counted last time, null if that never happened. */
    val readable: Flow<Map<FileKind, Long>?> = flow {
        emit(remembered())
        counted.collect { emit(it); remember(it) }
    }

    private suspend fun remembered(): Map<FileKind, Long>? {
        val saved = store.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }.first()
        return kinds.associateWith { saved[key(it)] ?: return null }
    }

    private suspend fun remember(sums: Map<FileKind, Long>) {
        try {
            store.edit { saved -> sums.forEach { (kind, bytes) -> saved[key(kind)] = bytes } }
        } catch (_: IOException) { /* it is only a memory, the next start counts again */ }
    }

    private companion object {
        val kinds = FileKind.entries - FileKind.App
        fun key(kind: FileKind) = longPreferencesKey("bytes_${kind.name}")
    }
}
