package id.rak.app.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.data.db.SongEntity
import id.rak.app.ui.components.RakSheet
import id.rak.app.ui.files.SheetAction
import id.rak.app.ui.music.detailOf

@Immutable
class SongActions(
    val like: (SongEntity) -> Unit = {},
    val add: (SongEntity, next: Boolean) -> Unit = { _, _ -> },
    val addToPlaylist: (SongEntity) -> Unit = {},
    /** Null where the song is not shown as part of a playlist. */
    val removeFromPlaylist: ((SongEntity) -> Unit)? = null,
    val showInFolder: (path: String) -> Unit = {},
)

/** What can be done with one song. [queueable] is false for the song that is already playing. */
@Composable
fun SongSheet(song: SongEntity, queueable: Boolean, actions: SongActions, onDismiss: () -> Unit) {
    fun then(action: () -> Unit): () -> Unit = { onDismiss(); action() }
    RakSheet(song.title, onDismiss, subtitle = detailOf(song)) {
        Column(Modifier.padding(top = 12.dp)) {
            if (queueable) {
                SheetAction(stringResource(R.string.action_play_next), R.drawable.ic_skip_next, then { actions.add(song, true) })
                SheetAction(stringResource(R.string.action_add_to_queue), R.drawable.ic_queue_music, then { actions.add(song, false) })
            }
            val liked = song.likedAt != null
            SheetAction(stringResource(if (liked) R.string.action_unlike else R.string.action_like_song), if (liked) R.drawable.ic_favorite_fill else R.drawable.ic_favorite, then { actions.like(song) })
            SheetAction(stringResource(R.string.playlist_add), R.drawable.ic_playlist_add, then { actions.addToPlaylist(song) })
            actions.removeFromPlaylist?.let { remove -> SheetAction(stringResource(R.string.playlist_remove), R.drawable.ic_playlist_remove, then { remove(song) }) }
            SheetAction(stringResource(R.string.action_show_in_folder), R.drawable.ic_folder_open, then { actions.showInFolder(song.path) })
        }
    }
}
