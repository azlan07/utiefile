package id.rak.app.data.music

import id.rak.app.core.NaturalOrder
import id.rak.app.core.foldForSearch
import id.rak.app.core.signalsIn
import id.rak.app.data.db.SongDao
import id.rak.app.data.db.SongEntity
import id.rak.app.data.files.PathChange
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** utiefile's own notes about songs, kept in step with Android's media index (DATABASE, invariants 1 to 3). */
class MusicRepository(
    private val dao: SongDao,
    private val source: AudioSource,
    private val exists: (String) -> Boolean = { File(it).exists() },
    private val now: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val lock = Mutex()

    /** Everything that is really there, by title. */
    val songs: Flow<List<SongEntity>> = dao.observe()

    /** Syncs now and after every change of the index, until cancelled. */
    suspend fun keepInSync() = coroutineScope {
        val changes = source.changes.signalsIn(this) // before the first look, which can take a while
        launch {
            changes.collectLatest {
                delay(QUIET_MILLIS) // the index changes row by row while something is being copied
                sync()
            }
        }
        sync()
    }

    suspend fun sync() = withContext(io) {
        lock.withLock {
            val found = source.scan() ?: return@withLock
            val known = dao.all()
            val byPath = known.associateBy { it.path }
            val seen = HashSet<String>(found.size)
            val fresh = mutableListOf<AudioFile>()
            val changed = mutableListOf<SongEntity>()
            for (file in found) {
                if (!seen.add(file.path)) continue
                val old = byPath[file.path]
                if (old == null) fresh += file else file.into(old).let { if (it != old) changed += it }
            }

            // A song that vanished while an identical one appeared was moved by another app.
            val gone = known.filter { it.path !in seen && !exists(it.path) }
            val lost = gone.groupByTo(HashMap()) { Fingerprint(it.sizeBytes, it.durationMs, it.path.fileName()) }
            val added = mutableListOf<SongEntity>()
            for (file in fresh) {
                val moved = lost[Fingerprint(file.sizeBytes, file.durationMs, file.path.fileName())]?.removeLastOrNull()
                if (moved != null) changed += file.into(moved) else added += file.into(null)
            }
            val today = now()
            for (song in lost.values.flatten()) if (!song.missing) changed += song.copy(missing = true, missingSince = today)
            dao.write(added, changed, forgetBefore = today - FORGET_MILLIS)
        }
    }

    /** Files that utiefile itself moved, renamed or deleted: likes and playlists go along at once. */
    suspend fun onPathsChanged(changes: List<PathChange>) = withContext(io) {
        lock.withLock {
            for ((from, to) in changes) {
                if (from == null) continue
                val songs = dao.under(from, "$from/")
                if (to == null) {
                    dao.update(songs.map { it.copy(missing = true, missingSince = now()) })
                } else {
                    for (song in songs) {
                        val path = to + song.path.removePrefix(from)
                        dao.free(path, song.id)
                        dao.update(listOf(song.copy(path = path, searchKey = searchKey(song.title, song.artist, song.album, path), missing = false, missingSince = null)))
                    }
                }
            }
        }
    }

    suspend fun find(path: String): SongEntity? = dao.find(path)

    /** Songs for [paths], in that order. Files the index has not seen yet are simply not in the map. */
    suspend fun findAll(paths: Collection<String>): Map<String, SongEntity> =
        paths.chunked(MAX_ARGUMENTS).flatMap { dao.findAll(it) }.associateBy { it.path }

    /** The songs among [paths] and in folders among them, each once, folders in their own order. */
    suspend fun songsIn(paths: List<String>): List<SongEntity> = withContext(io) {
        paths.flatMap { path -> dao.under(path, "$path/").filter { !it.missing }.sortedWith { a, b -> NaturalOrder.compare(a.path, b.path) } }.distinctBy { it.id }
    }

    /** Path to length for the songs in [folder] and below. */
    fun durationsIn(folder: String): Flow<Map<String, Long>> =
        dao.durations("$folder/", "${folder}0").map { songs -> songs.associate { it.path to it.durationMs } }.distinctUntilChanged() // "0" follows "/"

    suspend fun setLiked(path: String, liked: Boolean) = dao.setLiked(path, if (liked) now() else null)

    suspend fun markPlayed(path: String) = dao.markPlayed(path, now())

    private fun AudioFile.into(old: SongEntity?): SongEntity {
        val name = path.fileName()
        val title = title?.trim()?.takeUnless { it.isEmpty() } ?: name.substringBeforeLast('.')
        val base = old ?: SongEntity(
            path = path, mediaId = mediaId, title = title, artist = null, album = null, albumId = null, track = null,
            durationMs = 0, sizeBytes = 0, addedAt = addedAt, modifiedAt = 0, searchKey = "",
        )
        return base.copy(
            path = path, mediaId = mediaId, title = title, artist = artist, album = album, albumId = albumId, track = track, durationMs = durationMs,
            sizeBytes = sizeBytes, modifiedAt = modifiedAt, searchKey = searchKey(title, artist, album, path), missing = false, missingSince = null,
        )
    }

    private data class Fingerprint(val size: Long, val duration: Long, val name: String)

    companion object {
        private const val QUIET_MILLIS = 700L
        private const val FORGET_MILLIS = 30L * 24 * 60 * 60 * 1000
        private const val MAX_ARGUMENTS = 500

        internal fun searchKey(title: String, artist: String?, album: String?, path: String) =
            foldForSearch(listOfNotNull(title, artist, album, path.fileName()).joinToString(" "))
    }
}

internal fun String.fileName() = substringAfterLast('/')
