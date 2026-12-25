package id.rak.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TrashDao {
    @Query("SELECT * FROM trash ORDER BY deletedAt DESC, originalPath")
    fun observe(): Flow<List<TrashEntity>>

    @Query("SELECT * FROM trash")
    suspend fun all(): List<TrashEntity>

    @Query("SELECT * FROM trash WHERE id = :id")
    suspend fun find(id: String): TrashEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun add(entry: TrashEntity)

    @Query("DELETE FROM trash WHERE id = :id")
    suspend fun remove(id: String)
}

@Dao
interface FolderViewDao {
    @Query("SELECT * FROM folder_view WHERE path = :path")
    fun observe(path: String): Flow<FolderViewEntity?>

    @Upsert
    suspend fun save(view: FolderViewEntity)
}

@Dao
abstract class SongDao {
    /** Everything below [after], up to but not including [before]. The index on path makes this quick in any library. */
    @Query("SELECT path, durationMs FROM song WHERE path > :after AND path < :before AND missing = 0")
    abstract fun durations(after: String, before: String): Flow<List<SongLength>>

    @Query("SELECT * FROM song WHERE missing = 0 ORDER BY title COLLATE NOCASE")
    abstract fun observe(): Flow<List<SongEntity>>

    @Query("SELECT * FROM song")
    abstract suspend fun all(): List<SongEntity>

    @Query("SELECT * FROM song WHERE path = :path AND missing = 0")
    abstract suspend fun find(path: String): SongEntity?

    @Query("SELECT * FROM song WHERE path IN (:paths) AND missing = 0")
    abstract suspend fun findAll(paths: List<String>): List<SongEntity>

    /** [folder] ends with a slash. Compared as text, because % and _ are allowed in file names. */
    @Query("SELECT * FROM song WHERE path = :path OR substr(path, 1, length(:folder)) = :folder")
    abstract suspend fun under(path: String, folder: String): List<SongEntity>

    @Insert
    abstract suspend fun add(songs: List<SongEntity>)

    @Update
    abstract suspend fun update(songs: List<SongEntity>)

    @Query("DELETE FROM song WHERE path = :path AND id != :keep")
    abstract suspend fun free(path: String, keep: Long)

    @Query("DELETE FROM song WHERE missing = 1 AND missingSince < :before")
    abstract suspend fun forget(before: Long)

    @Query("UPDATE song SET likedAt = :at WHERE path = :path")
    abstract suspend fun setLiked(path: String, at: Long?)

    @Query("UPDATE song SET lastPlayedAt = :at, playCount = playCount + 1 WHERE path = :path")
    abstract suspend fun markPlayed(path: String, at: Long)

    @Transaction
    open suspend fun write(added: List<SongEntity>, changed: List<SongEntity>, forgetBefore: Long) {
        if (changed.isNotEmpty()) update(changed)
        if (added.isNotEmpty()) add(added)
        forget(forgetBefore)
    }
}

@Dao
abstract class QueueDao {
    @Query("SELECT * FROM queue_item ORDER BY position")
    abstract suspend fun all(): List<QueueItemEntity>

    @Query("DELETE FROM queue_item")
    abstract suspend fun clear()

    @Insert
    abstract suspend fun add(items: List<QueueItemEntity>)

    @Transaction
    open suspend fun replace(items: List<QueueItemEntity>) {
        clear()
        add(items)
    }
}

@Dao
abstract class RecentDao {
    @Query("SELECT * FROM recent_file ORDER BY openedAt DESC")
    abstract fun observe(): Flow<List<RecentFileEntity>>

    @Query("SELECT COUNT(*) FROM recent_file")
    abstract suspend fun count(): Int

    @Upsert
    abstract suspend fun save(file: RecentFileEntity)

    @Query("DELETE FROM recent_file WHERE path NOT IN (SELECT path FROM recent_file ORDER BY openedAt DESC LIMIT :keep)")
    abstract suspend fun trim(keep: Int)

    @Query("SELECT * FROM recent_file WHERE path = :path OR substr(path, 1, length(:folder)) = :folder")
    protected abstract suspend fun under(path: String, folder: String): List<RecentFileEntity>

    @Query("DELETE FROM recent_file WHERE path = :path")
    protected abstract suspend fun forget(path: String)

    @Transaction
    open suspend fun move(from: String, to: String) {
        for (file in under(from, "$from/")) {
            forget(file.path)
            save(file.copy(path = to + file.path.removePrefix(from)))
        }
    }
}

@Dao
interface WaveformDao {
    @Query("SELECT * FROM waveform WHERE path = :path")
    suspend fun find(path: String): WaveformEntity?

    @Upsert
    suspend fun save(waveform: WaveformEntity)
}

data class SongLength(val path: String, val durationMs: Long)

data class PlaylistPlace(val playlistId: Long, val songId: Long)

@Dao
abstract class PlaylistDao {
    @Query("SELECT * FROM playlist")
    abstract fun observe(): Flow<List<PlaylistEntity>>

    @Query("SELECT playlistId, songId FROM playlist_song ORDER BY playlistId, position")
    abstract fun observeSongs(): Flow<List<PlaylistPlace>>

    @Insert
    protected abstract suspend fun insert(playlist: PlaylistEntity): Long

    @Query("UPDATE playlist SET name = :name WHERE id = :id")
    abstract suspend fun rename(id: Long, name: String)

    /** The rows of its songs go along (foreign key). */
    @Query("DELETE FROM playlist WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Query("DELETE FROM playlist_song WHERE playlistId = :id AND songId = :songId")
    abstract suspend fun remove(id: Long, songId: Long)

    @Query("SELECT COUNT(*) FROM playlist WHERE id = :id")
    protected abstract suspend fun count(id: Long): Int

    @Query("SELECT songId FROM playlist_song WHERE playlistId = :id ORDER BY position")
    protected abstract suspend fun songsOf(id: Long): List<Long>

    @Query("SELECT MAX(position) FROM playlist_song WHERE playlistId = :id")
    protected abstract suspend fun lastPosition(id: Long): Int?

    @Query("SELECT EXISTS(SELECT 1 FROM song WHERE id = :id)")
    protected abstract suspend fun hasSong(id: Long): Boolean

    @Query("DELETE FROM playlist_song WHERE playlistId = :id")
    protected abstract suspend fun empty(id: Long)

    @Insert
    protected abstract suspend fun insert(songs: List<PlaylistSongEntity>)

    @Transaction
    open suspend fun create(playlist: PlaylistEntity, songs: List<Long>): Long = insert(playlist).also { append(it, songs) }

    /** At the end, without those that are in it already. Returns how many are new. */
    @Transaction
    open suspend fun append(id: Long, songs: List<Long>): Int {
        if (count(id) == 0) return 0
        val there = songsOf(id).toSet()
        val fresh = songs.distinct().filter { it !in there && hasSong(it) }
        val start = (lastPosition(id) ?: -1) + 1
        insert(fresh.mapIndexed { index, song -> PlaylistSongEntity(id, song, start + index) })
        return fresh.size
    }

    /** [shown] is the new order of the songs on screen. Songs that are away for the moment keep their places between them. */
    @Transaction
    open suspend fun reorder(id: Long, shown: List<Long>) {
        val songs = songsOf(id)
        val there = songs.toSet()
        val moving = shown.filterTo(LinkedHashSet()) { it in there }
        val next = moving.iterator()
        val order = songs.map { if (it in moving) next.next() else it }
        empty(id)
        insert(order.mapIndexed { index, song -> PlaylistSongEntity(id, song, index) })
    }
}

@Dao
interface CloudDao {
    @Query("SELECT * FROM cloud_entry WHERE parentId = :folder")
    fun observe(folder: String): Flow<List<CloudEntryEntity>>

    @Query("SELECT fetchedAt FROM cloud_folder WHERE id = :folder")
    fun observeFetched(folder: String): Flow<Long?>

    @Query("SELECT * FROM cloud_entry WHERE id = :id")
    suspend fun entry(id: String): CloudEntryEntity?

    @Upsert
    suspend fun put(entries: List<CloudEntryEntity>)

    @Query("SELECT * FROM cloud_entry WHERE id IN (:ids)")
    fun observeAll(ids: List<String>): Flow<List<CloudEntryEntity>>

    @Query("DELETE FROM cloud_entry WHERE parentId = :folder AND fetchedAt < :before")
    suspend fun dropOlder(folder: String, before: Long)

    @Upsert
    suspend fun put(folder: CloudFolderEntity)

    @Query("DELETE FROM cloud_entry WHERE id IN (:ids)")
    suspend fun drop(ids: List<String>)

    @Query("DELETE FROM cloud_entry")
    suspend fun dropEntries()

    @Query("DELETE FROM cloud_folder")
    suspend fun dropFolders()

    /** The folder was read to its end at [at]. */
    @Transaction
    suspend fun finish(folder: String, at: Long) {
        dropOlder(folder, at)
        put(CloudFolderEntity(folder, at))
    }

    @Transaction
    suspend fun clear() {
        dropEntries()
        dropFolders()
    }
}

@Dao
interface TransferDao {
    @Insert
    suspend fun add(items: List<TransferEntity>)

    @Query("SELECT * FROM transfer ORDER BY id")
    suspend fun all(): List<TransferEntity>

    @Query("SELECT * FROM transfer WHERE batch = :batch ORDER BY id")
    suspend fun of(batch: String): List<TransferEntity>

    @Query("SELECT * FROM transfer WHERE id = :id")
    suspend fun find(id: Long): TransferEntity?

    @Query("UPDATE transfer SET uploadUrl = :url WHERE id = :id")
    suspend fun setUploadUrl(id: Long, url: String?)

    @Query("DELETE FROM transfer WHERE id = :id")
    suspend fun drop(id: Long)

    @Transaction
    suspend fun replace(id: Long, by: List<TransferEntity>) {
        drop(id)
        add(by)
    }

    @Query("DELETE FROM transfer WHERE batch = :batch")
    suspend fun dropBatch(batch: String)

    @Query("DELETE FROM transfer WHERE service = :service")
    suspend fun dropService(service: String)
}
