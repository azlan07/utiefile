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
