package id.rak.app.playback

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import id.rak.app.data.db.QueueDao
import id.rak.app.data.db.QueueItemEntity
import id.rak.app.data.files.PathChange
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/** The queue as it was left, so that opening utiefile tomorrow continues where it stopped (AC-11-5). */
class QueueStore(private val dao: QueueDao, private val store: DataStore<Preferences>, private val exists: (String) -> Boolean) {
    private val lock = Mutex()

    data class Entry(val path: String, val originalPosition: Int)
    data class Place(val index: Int, val positionMs: Long, val shuffled: Boolean, val repeatMode: Int)
    data class Saved(val entries: List<Entry>, val place: Place)

    suspend fun saveQueue(entries: List<Entry>) = lock.withLock {
        // An address that another app lent us is worthless after a restart.
        dao.replace(entries.filterNot { "://" in it.path }.mapIndexed { index, entry -> QueueItemEntity(index, entry.path, entry.originalPosition) })
    }

    suspend fun savePlace(place: Place) = lock.withLock {
        try {
            store.edit {
                it[INDEX] = place.index
                it[POSITION] = place.positionMs
                it[SHUFFLED] = place.shuffled
                it[REPEAT] = place.repeatMode
            }
            Unit
        } catch (_: IOException) {
            // A full disk must not stop the music.
        }
    }

    /** Without the songs that are gone. Null when nothing is left. */
    suspend fun load(): Saved? = lock.withLock {
        val prefs = store.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }.first()
        val all = dao.all()
        val index = prefs[INDEX] ?: 0
        val present = all.filter { exists(it.path) }
        if (present.isEmpty()) return@withLock null
        val current = all.getOrNull(index)
        val at = present.indexOfFirst { it.position >= index }.coerceAtLeast(0)
        val position = if (present[at] === current) prefs[POSITION] ?: 0 else 0
        Saved(present.map { Entry(it.path, it.originalPosition) }, Place(at, position, prefs[SHUFFLED] ?: false, prefs[REPEAT] ?: 0))
    }

    /** For changes made while no player is alive. */
    suspend fun onPathsChanged(changes: List<PathChange>) = lock.withLock {
        val before = dao.all()
        val after = before.map { item ->
            changes.fold(item) { now, (from, to) ->
                if (from != null && to != null && (now.path == from || now.path.startsWith("$from/"))) now.copy(path = to + now.path.removePrefix(from)) else now
            }
        }
        if (after != before) dao.replace(after)
    }

    private companion object {
        val INDEX = intPreferencesKey("index")
        val POSITION = longPreferencesKey("position")
        val SHUFFLED = booleanPreferencesKey("shuffled")
        val REPEAT = intPreferencesKey("repeat")
    }
}
