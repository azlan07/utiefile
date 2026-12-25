package id.rak.app.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    version = 2,
    entities = [
        SongEntity::class, PlaylistEntity::class, PlaylistSongEntity::class, WaveformEntity::class,
        TrashEntity::class, RecentFileEntity::class, FolderViewEntity::class, QueueItemEntity::class,
        CloudEntryEntity::class, CloudFolderEntity::class, TransferEntity::class,
    ],
    autoMigrations = [AutoMigration(from = 1, to = 2)], // only new tables
)
abstract class RakDatabase : RoomDatabase() {
    abstract fun trash(): TrashDao
    abstract fun folderViews(): FolderViewDao
    abstract fun songs(): SongDao
    abstract fun queue(): QueueDao
    abstract fun waveforms(): WaveformDao
    abstract fun recents(): RecentDao
    abstract fun playlists(): PlaylistDao
    abstract fun cloud(): CloudDao
    abstract fun transfers(): TransferDao

    companion object {
        fun open(context: Context) = Room.databaseBuilder(context, RakDatabase::class.java, "rak.db").build()
    }
}
