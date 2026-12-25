package id.rak.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** The database is an index and a notebook. The files themselves stay the source of truth. */
@Entity(
    tableName = "song",
    indices = [Index("path", unique = true), Index("albumId")],
)
data class SongEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val path: String,
    val mediaId: Long?,
    val title: String,
    val artist: String?,
    val album: String?,
    val albumId: Long?,
    val track: Int?,
    val durationMs: Long,
    val sizeBytes: Long,
    val addedAt: Long,
    val modifiedAt: Long,
    /** Folded title, artist, album and file name, see `foldForSearch`. */
    val searchKey: String,
    val likedAt: Long? = null,
    @ColumnInfo(defaultValue = "0") val playCount: Int = 0,
    val lastPlayedAt: Long? = null,
    /** True while the file cannot be found. The row waits 30 days so likes and playlists survive a move. */
    @ColumnInfo(defaultValue = "0") val missing: Boolean = false,
    val missingSince: Long? = null,
)

@Entity(tableName = "playlist")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

@Entity(
    tableName = "playlist_song",
    primaryKeys = ["playlistId", "position"],
    foreignKeys = [
        ForeignKey(PlaylistEntity::class, ["id"], ["playlistId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(SongEntity::class, ["id"], ["songId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("songId")],
)
data class PlaylistSongEntity(val playlistId: Long, val songId: Long, val position: Int)

@Entity(tableName = "waveform")
class WaveformEntity(@PrimaryKey val path: String, val modifiedAt: Long, val buckets: ByteArray)

@Entity(tableName = "trash")
data class TrashEntity(
    /** Also the name of its folder in the Trash. */
    @PrimaryKey val id: String,
    val originalPath: String,
    val volumeRoot: String,
    val sizeBytes: Long,
    val isDirectory: Boolean,
    val deletedAt: Long,
)

@Entity(tableName = "recent_file")
data class RecentFileEntity(@PrimaryKey val path: String, val openedAt: Long)

@Entity(tableName = "folder_view")
data class FolderViewEntity(@PrimaryKey val path: String, val sort: String, val descending: Boolean, val grid: Boolean)

@Entity(tableName = "queue_item")
data class QueueItemEntity(
    @PrimaryKey val position: Int,
    val path: String,
    /** Where it stood before shuffling. */
    val originalPosition: Int,
)

/** One line of a Drive folder, so that it opens at once and also without internet. May be thrown away at any time. */
@Entity(tableName = "cloud_entry", indices = [Index("parentId")])
data class CloudEntryEntity(
    @PrimaryKey val id: String,
    val parentId: String,
    val name: String,
    val mimeType: String,
    /** Where a shortcut leads. */
    val targetId: String? = null,
    /** Google's own documents have none. */
    val sizeBytes: Long?,
    val modifiedAt: Long,
    /** The look at the folder that has found it. Older ones are gone from Drive. */
    val fetchedAt: Long,
)

/** When a Drive folder was read to its end. */
@Entity(tableName = "cloud_folder")
data class CloudFolderEntity(@PrimaryKey val id: String, val fetchedAt: Long)

/** One file on its way up or down. The row goes when the file has arrived, was skipped or cannot be sent. */
@Entity(tableName = "transfer")
data class TransferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Files that were sent off together. */
    val batch: String = "",
    val service: String,
    val upload: Boolean,
    /** The file or folder to send, or the folder to put it in. */
    val localPath: String,
    val name: String,
    val sizeBytes: Long,
    val modifiedAt: Long,
    /** What to fetch. For an upload to Drive the file to replace. */
    val remoteId: String? = null,
    /** The Drive folder or Immich album to put it in. */
    val remoteParent: String? = null,
    val mimeType: String? = null,
    /** Drive's address for exactly this upload: it knows how much has arrived. */
    val uploadUrl: String? = null,
    /** How the place is called in the progress sheet. */
    val targetName: String,
)
