package id.rak.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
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
