package id.rak.app.playback

import id.rak.app.data.files.PathChange
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Which file is behind each queue entry. The player only knows the entry, and asks here whenever it opens it,
 * so a song that is renamed or moved while it plays goes on without a gap.
 */
class QueueFiles {
    private val paths = ConcurrentHashMap<String, String>()

    private val _changes = MutableSharedFlow<Change>(extraBufferCapacity = 64)
    val changes: SharedFlow<Change> = _changes.asSharedFlow()

    /** Titles of songs whose file could not be played. */
    val unplayable: SharedFlow<String> get() = _unplayable
    private val _unplayable = MutableSharedFlow<String>(extraBufferCapacity = 8)

    fun reportUnplayable(title: String) {
        _unplayable.tryEmit(title)
    }

    /** [gone] are the entries whose file was deleted. The others only have a new path. */
    data class Change(val gone: Set<String>)

    /** A file path, or the address of something that is not a file on this phone. */
    fun register(path: String): String = UUID.randomUUID().toString().also { paths[it] = path }

    fun pathOf(id: String): String? = paths[id]

    fun keepOnly(ids: Set<String>) {
        paths.keys.retainAll(ids)
    }

    fun onPathsChanged(changes: List<PathChange>) {
        val gone = mutableSetOf<String>()
        var moved = false
        for ((from, to) in changes) {
            if (from == null) continue
            for ((id, path) in paths) {
                if (path != from && !path.startsWith("$from/")) continue
                if (to == null) gone += id else { paths[id] = to + path.removePrefix(from); moved = true }
            }
        }
        if (moved || gone.isNotEmpty()) _changes.tryEmit(Change(gone))
    }
}
