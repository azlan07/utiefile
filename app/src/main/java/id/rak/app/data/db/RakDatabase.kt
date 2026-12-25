package id.rak.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    version = 1,
    entities = [
        SongEntity::class, PlaylistEntity::class, PlaylistSongEntity::class, WaveformEntity::class,
        TrashEntity::class, RecentFileEntity::class, FolderViewEntity::class, QueueItemEntity::class,
    ],
)
abstract class RakDatabase : RoomDatabase() {
    abstract fun trash(): TrashDao
    abstract fun folderViews(): FolderViewDao
    abstract fun songs(): SongDao
    abstract fun queue(): QueueDao
    abstract fun waveforms(): WaveformDao
    abstract fun recents(): RecentDao
    abstract fun playlists(): PlaylistDao

    companion object {
        fun open(context: Context) = Room.databaseBuilder(context, RakDatabase::class.java, "rak.db").build()
    }
}
