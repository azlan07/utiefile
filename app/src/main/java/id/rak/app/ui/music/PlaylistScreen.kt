package id.rak.app.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.data.db.SongEntity
import id.rak.app.ui.components.Artwork
import id.rak.app.ui.components.BlockEdge
import id.rak.app.ui.components.CoverArt
import id.rak.app.ui.components.DragHandle
import id.rak.app.ui.components.EmptyState
import id.rak.app.ui.components.Place
import id.rak.app.ui.components.PlayAllButton
import id.rak.app.ui.components.RakSheet
import id.rak.app.ui.components.inBlock
import id.rak.app.ui.components.rememberOrdered
import id.rak.app.ui.components.reordered
import id.rak.app.ui.components.rowActions
import id.rak.app.ui.files.SheetAction
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType

/** The playlist tab. "Disukai" and "Paling sering diputar" are always there, also while they are empty. */
@Composable
internal fun Playlists(lists: List<SongList>, actions: MusicActions) {
    LazyColumn(Modifier.fillMaxSize().testTag("groups"), contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)) {
        itemsIndexed(lists, key = { _, list -> list.key }) { index, list ->
            Row(
                Modifier.fillMaxWidth().inBlock(Place.of(index, lists.size)).clickable(role = Role.Button) { actions.openPlaylist(list) }.defaultMinSize(minHeight = 72.dp).padding(start = BlockEdge, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ListCover(list, Modifier.size(52.dp).clip(RakShape.tile))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(list.title(), style = RakType.rowTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.count_songs, Formatters.count(list.songs.size)), style = RakType.rowMeta, color = LocalRakColors.current.inkMuted)
                }
                Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = LocalRakColors.current.inkMuted)
            }
        }
        item(key = "create") {
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp).inBlock(Place.Only).clickable(role = Role.Button, onClick = actions.createPlaylist).defaultMinSize(minHeight = 72.dp).padding(horizontal = BlockEdge),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(52.dp).clip(RakShape.tile).background(LocalRakColors.current.surfaceHigh), Alignment.Center) { Icon(painterResource(R.drawable.ic_add), contentDescription = null) }
                Text(stringResource(R.string.playlist_create), Modifier.padding(start = 14.dp), style = RakType.rowTitle)
            }
        }
    }
}

@Composable
internal fun SongList.title() = kind.title?.let { stringResource(it) } ?: name

/** The cover of the first song. An empty playlist gets a pattern of its own. */
@Composable
private fun ListCover(list: SongList, modifier: Modifier) {
    val first = list.songs.firstOrNull()
    CoverArt(first?.cover, first?.artwork ?: Artwork.of(list.key + list.name), modifier)
}

@Immutable
class PlaylistActions(
    val back: () -> Unit = {},
    val rename: () -> Unit = {},
    val delete: () -> Unit = {},
    val reorder: (List<SongEntity>) -> Unit = {},
    val remove: (SongEntity) -> Unit = {},
)

/** One playlist. The songs of the owner's own playlists change places at their handle. */
@Composable
fun PlaylistScreen(list: SongList, current: String?, music: MusicActions, actions: PlaylistActions) {
    var menu by rememberSaveable { mutableStateOf(false) }
    val own = list.kind == ListKind.Own
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(actions.back, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back)) }
            if (own) IconButton({ menu = true }, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.playlist_menu)) }
            else if (list.songs.isNotEmpty()) IconButton({ music.addToPlaylist(list.songs) }, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_playlist_add), stringResource(R.string.playlist_add)) }
        }
        val state = rememberLazyListState()
        val move = { from: Int, to: Int -> actions.reorder(list.songs.toMutableList().apply { add(to, removeAt(from)) }) }
        val ordered = rememberOrdered(list.songs, state, { it.id }, first = 1, onMove = move)
        LazyColumn(Modifier.fillMaxSize().testTag("songs"), state, contentPadding = PaddingValues(bottom = 16.dp)) {
            item(key = "header") { Header(list, music) }
            itemsIndexed(ordered.rows, key = { _, song -> song.id }, contentType = { _, _ -> "song" }) { index, song ->
                val play = { music.play(ordered.rows, index) }
                if (!own) return@itemsIndexed SongLine(song, song.path == current, music.songMenu, play, Modifier.animateItem(), place = Place.of(index, ordered.rows.size))
                SongLine(
                    song, song.path == current, music.songMenu, play,
                    reordered(ordered.reorder, song.id).rowActions(
                        onUp = if (index > 0) ({ move(index, index - 1) }) else null,
                        onDown = if (index < ordered.rows.lastIndex) ({ move(index, index + 1) }) else null,
                        stringResource(R.string.playlist_remove), onRemove = { actions.remove(song) },
                    ),
                    trailing = { DragHandle(ordered.reorder, song.id, song.title) }, place = Place.of(index, ordered.rows.size),
                )
            }
        }
    }
    if (menu) {
        RakSheet(list.name, onDismiss = { menu = false }) {
            Column(Modifier.padding(top = 12.dp)) {
                SheetAction(stringResource(R.string.action_rename), R.drawable.ic_edit, { menu = false; actions.rename() })
                SheetAction(stringResource(R.string.playlist_delete), R.drawable.ic_delete, { menu = false; actions.delete() })
            }
        }
    }
}

@Composable
private fun Header(list: SongList, music: MusicActions) {
    Column(Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ListCover(list, Modifier.padding(end = 16.dp).size(112.dp).clip(RakShape.tile))
            Column {
                Text(list.title(), Modifier.semantics { heading() }, style = RakType.displayTitle, maxLines = 3, overflow = TextOverflow.Ellipsis)
                val songs = list.songs
                Text(if (songs.isEmpty()) stringResource(R.string.count_songs, 0) else songsAndTime(songs.size, songs.sumOf { it.durationMs }), Modifier.padding(top = 2.dp), style = RakType.rowMeta, color = LocalRakColors.current.inkMuted)
            }
        }
        if (list.songs.isEmpty()) {
            val (title, body) = when (list.kind) {
                ListKind.Liked -> R.string.playlist_no_liked_title to R.string.playlist_no_liked_body
                ListKind.Played -> R.string.playlist_no_played_title to R.string.playlist_no_played_body
                ListKind.Own -> R.string.playlist_empty_title to R.string.playlist_empty_body
            }
            EmptyState(stringResource(title), stringResource(body))
        } else {
            PlayAllButton(stringResource(R.string.action_play_all), { music.play(list.songs, 0) }, { music.shuffle(list.songs) }, Modifier.padding(top = 16.dp))
        }
    }
}
