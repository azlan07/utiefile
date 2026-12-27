package id.rak.app.ui.music

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import id.rak.app.data.music.Cover
import id.rak.app.data.music.PlayerColors
import id.rak.app.ui.components.AlbumShelf
import id.rak.app.ui.components.AlbumWidth
import id.rak.app.ui.components.BlockEdge
import id.rak.app.ui.components.CoverArt
import id.rak.app.ui.components.EmptyState
import id.rak.app.ui.components.FolderShape
import id.rak.app.ui.components.Place
import id.rak.app.ui.components.PlayAllButton
import id.rak.app.ui.components.RakSheet
import id.rak.app.ui.components.ScreenColumn
import id.rak.app.ui.components.SegmentRow
import id.rak.app.ui.components.Sleeve
import id.rak.app.ui.components.SongRow
import id.rak.app.ui.components.inBlock
import id.rak.app.ui.components.sideways
import id.rak.app.ui.components.yields
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType
import id.rak.app.ui.theme.hasLargeText

/** The music tab before access was given. */
@Composable
fun MusicAccessScreen(blocked: Boolean, onGrant: () -> Unit) {
    ScreenColumn(stringResource(R.string.tab_music)) {
        EmptyState(
            stringResource(R.string.music_access_title),
            stringResource(if (blocked) R.string.permission_blocked else R.string.music_access_body),
            action = stringResource(R.string.action_grant_music),
            onAction = onGrant,
        )
    }
}

@Immutable
data class MusicActions(
    /** All of [songs] become the queue, starting with the one at [start]. */
    val play: (songs: List<SongEntity>, start: Int) -> Unit = { _, _ -> },
    val shuffle: (songs: List<SongEntity>) -> Unit = {},
    val openGroup: (MusicTab, SongGroup) -> Unit = { _, _ -> },
    val songMenu: (SongEntity) -> Unit = {},
    val openTab: (MusicTab) -> Unit = {},
    val sortBy: (SongSort) -> Unit = {},
    val colorsOf: suspend (Cover) -> PlayerColors? = { null },
    val search: () -> Unit = {},
    val openPlaylist: (SongList) -> Unit = {},
    val createPlaylist: () -> Unit = {},
    val addToPlaylist: (List<SongEntity>) -> Unit = {},
)

/** [current] is the path of the song that is playing. */
@Composable
fun MusicScreen(state: MusicUiState?, tab: MusicTab, current: String?, actions: MusicActions) {
    var sorting by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = RakSpace.edge, end = 12.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.tab_music), Modifier.weight(1f).semantics { heading() }, style = RakType.displayTitle)
            IconButton(actions.search, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_search), stringResource(R.string.search_hint)) }
            IconButton({ sorting = true }, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_sort), stringResource(R.string.music_sort)) }
        }
        SegmentRow(
            MusicTab.entries.map { stringResource(it.label) }, tab.ordinal, { actions.openTab(MusicTab.entries[it]) },
            Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 12.dp, bottom = 8.dp),
        )
        when {
            state == null -> Unit // reading the database takes a blink, a skeleton would only flicker
            state.songs.isEmpty() -> EmptyState(stringResource(R.string.music_empty_title), stringResource(R.string.music_empty_body))
            else -> AnimatedContent(tab, Modifier.fillMaxSize(), transitionSpec = { sideways(targetState > initialState) }, label = "tab") { tab -> when (tab) {
                MusicTab.Songs -> SongList(state, current, actions)
                MusicTab.Albums -> Albums(state.albums, actions)
                MusicTab.Artists -> Groups(state.artists, tab, actions, R.string.music_no_artists_title, R.string.music_no_artists_body)
                MusicTab.Folders -> Groups(state.folders, tab, actions, R.string.music_empty_title, R.string.music_empty_body)
                MusicTab.Playlists -> Playlists(state.playlists, actions)
            } }
        }
    }
    if (sorting) SongSortSheet(state?.sort ?: SongSort.Title, { sorting = false; actions.sortBy(it); actions.openTab(MusicTab.Songs) }, onDismiss = { sorting = false })
}

@Composable
private fun SongList(state: MusicUiState, current: String?, actions: MusicActions) {
    LazyColumn(Modifier.fillMaxSize().testTag("songs"), contentPadding = PaddingValues(bottom = 16.dp)) {
        item(key = "shelf", contentType = "shelf") { Shelf(state, actions) }
        itemsIndexed(state.songs, key = { _, song -> song.id }, contentType = { _, _ -> "song" }) { index, song ->
            SongLine(song, song.path == current, actions.songMenu, { actions.play(state.songs, index) }, Modifier.animateItem(), place = Place.of(index, state.songs.size))
        }
    }
}

@Composable
internal fun SongLine(
    song: SongEntity, current: Boolean, onMenu: (SongEntity) -> Unit, onPlay: () -> Unit, modifier: Modifier = Modifier, trailing: (@Composable RowScope.() -> Unit)? = null,
    place: Place = Place.Only,
) = SongRow(
    song.title, detailOf(song), Formatters.duration(song.durationMs), song.cover, song.artwork, current, onPlay, modifier,
    onLongClick = { onMenu(song) }, longClickLabel = stringResource(R.string.action_song_menu), trailing = trailing, place = place,
)

@Composable
internal fun detailOf(song: SongEntity): String {
    val artist = song.artist ?: stringResource(R.string.music_unknown_artist)
    return song.album?.let { stringResource(R.string.song_and_album, artist, it) } ?: artist
}

@Composable
private fun Shelf(state: MusicUiState, actions: MusicActions) {
    val first = state.shelf.firstOrNull()
    Column(Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 12.dp)) {
        if (first != null) {
            val sleeves = remember(state.shelf) { state.shelf.map { Sleeve(it.key, it.name, it.first.cover, it.first.artwork) } }
            AlbumShelf(sleeves, actions.colorsOf, onPlay = { sleeve -> state.shelf.firstOrNull { it.key == sleeve.key }?.let { actions.play(it.songs, 0) } })
        }
        // With large text there is no room for both in one line.
        if (hasLargeText()) {
            Column(Modifier.padding(top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ShelfCaption(state, first)
                ShuffleAll({ actions.shuffle(state.songs) }, Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f)) { ShelfCaption(state, first) }
                ShuffleAll({ actions.shuffle(state.songs) })
            }
        }
    }
}

@Composable
private fun ShelfCaption(state: MusicUiState, first: SongGroup?) {
    if (first == null) return Text(stringResource(R.string.count_songs, Formatters.count(state.songs.size)), style = RakType.rowTitle)
    val played = first.lastPlayedAt > 0
    Column {
        Text(first.name, style = RakType.rowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            when (val artist = first.detail) {
                null -> stringResource(if (played) R.string.music_last_played_only else R.string.music_newest_only)
                else -> stringResource(if (played) R.string.music_last_played else R.string.music_newest, artist)
            },
            style = RakType.rowMeta, color = LocalRakColors.current.inkMuted, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ShuffleAll(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalRakColors.current
    Button(
        onClick, modifier.defaultMinSize(minHeight = 48.dp), shape = RakShape.full,
        colors = ButtonDefaults.buttonColors(colors.primary, colors.onPrimary), contentPadding = PaddingValues(start = 14.dp, end = 18.dp),
    ) {
        Icon(painterResource(R.drawable.ic_shuffle), contentDescription = null)
        Text(stringResource(R.string.music_shuffle_all), Modifier.padding(start = 8.dp), style = RakType.segment)
    }
}

@Composable
private fun Albums(albums: List<SongGroup>, actions: MusicActions) {
    if (albums.isEmpty()) return EmptyState(stringResource(R.string.music_no_albums_title), stringResource(R.string.music_no_albums_body))
    LazyVerticalGrid(
        GridCells.Adaptive(AlbumWidth), Modifier.fillMaxSize().testTag("albums"), rememberLazyGridState(),
        contentPadding = PaddingValues(start = RakSpace.edge, end = RakSpace.edge, top = 12.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        items(albums, key = { it.key }) { album ->
            val source = remember { MutableInteractionSource() }
            Column(Modifier.animateItem().yields(source).clip(RakShape.tile).clickable(role = Role.Button, interactionSource = source) { actions.openGroup(MusicTab.Albums, album) }) {
                CoverArt(album.first.cover, album.first.artwork, Modifier.fillMaxWidth().aspectRatio(1f).clip(RakShape.tile))
                Text(album.name, Modifier.padding(top = 8.dp), style = RakType.crumbHere.copy(fontSize = RakType.segment.fontSize), maxLines = if (hasLargeText()) 2 else 1, overflow = TextOverflow.Ellipsis)
                Text(album.detail ?: stringResource(R.string.music_various_artists), style = RakType.rowMeta, color = LocalRakColors.current.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Groups(groups: List<SongGroup>, tab: MusicTab, actions: MusicActions, emptyTitle: Int, emptyBody: Int) {
    if (groups.isEmpty()) return EmptyState(stringResource(emptyTitle), stringResource(emptyBody))
    LazyColumn(Modifier.fillMaxSize().testTag("groups"), rememberLazyListState(), contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)) {
        itemsIndexed(groups, key = { _, group -> group.key }) { index, group ->
            Row(
                Modifier.animateItem().fillMaxWidth().inBlock(Place.of(index, groups.size)).clickable(role = Role.Button) { actions.openGroup(tab, group) }.defaultMinSize(minHeight = 68.dp).padding(start = BlockEdge, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (tab == MusicTab.Folders) Box(Modifier.size(48.dp), Alignment.Center) { FolderShape(Modifier.size(44.dp, 36.dp)) }
                else CoverArt(group.first.cover, group.first.artwork, Modifier.size(48.dp).clip(RakShape.full))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(group.name, style = RakType.rowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.count_songs, Formatters.count(group.songs.size)), style = RakType.rowMeta, color = LocalRakColors.current.inkMuted)
                }
                Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = LocalRakColors.current.inkMuted)
            }
        }
    }
}

/** The songs of one album, artist or folder. [group] is null when nothing is left of it. */
@Composable
fun SongGroupScreen(group: SongGroup?, tab: MusicTab, current: String?, onBack: () -> Unit, actions: MusicActions) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onBack, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back)) }
            if (group != null) IconButton({ actions.addToPlaylist(group.songs) }, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_playlist_add), stringResource(R.string.playlist_add)) }
        }
        if (group == null) return EmptyState(stringResource(R.string.music_group_gone_title), stringResource(R.string.music_group_gone_body))
        LazyColumn(Modifier.fillMaxSize().testTag("songs"), contentPadding = PaddingValues(bottom = 16.dp)) {
            item(key = "header") {
                Column(Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, bottom = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (tab == MusicTab.Albums) CoverArt(group.first.cover, group.first.artwork, Modifier.padding(end = 16.dp).size(112.dp).clip(RakShape.tile))
                        Column {
                            Text(group.name, Modifier.semantics { heading() }, style = RakType.displayTitle, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            group.detail?.let { Text(it, Modifier.padding(top = 2.dp), style = RakType.body, color = LocalRakColors.current.inkMuted) }
                            Text(songsAndTime(group.songs.size, group.songs.sumOf { it.durationMs }), Modifier.padding(top = 2.dp), style = RakType.rowMeta, color = LocalRakColors.current.inkMuted)
                        }
                    }
                    PlayAllButton(stringResource(R.string.action_play_all), { actions.play(group.songs, 0) }, { actions.shuffle(group.songs) }, Modifier.padding(top = 16.dp))
                }
            }
            itemsIndexed(group.songs, key = { _, song -> song.id }, contentType = { _, _ -> "song" }) { index, song ->
                SongLine(song, song.path == current, actions.songMenu, { actions.play(group.songs, index) }, Modifier.animateItem(), place = Place.of(index, group.songs.size))
            }
        }
    }
}

/** "7 lagu, 29 menit". */
@Composable
internal fun songsAndTime(count: Int, millis: Long): String {
    val minutes = ((millis + 30_000) / 60_000).toInt()
    val time = if (minutes < 60) stringResource(R.string.time_minutes, minutes.coerceAtLeast(1)) else stringResource(R.string.time_hours, minutes / 60, minutes % 60)
    return stringResource(R.string.songs_and_time, Formatters.count(count), time)
}

private val MusicTab.label
    get() = when (this) {
        MusicTab.Songs -> R.string.music_tab_songs
        MusicTab.Albums -> R.string.music_tab_albums
        MusicTab.Artists -> R.string.music_tab_artists
        MusicTab.Folders -> R.string.music_tab_folders
        MusicTab.Playlists -> R.string.music_tab_playlists
    }

@Composable
private fun SongSortSheet(sort: SongSort, onSort: (SongSort) -> Unit, onDismiss: () -> Unit) {
    val colors = LocalRakColors.current
    RakSheet(stringResource(R.string.music_sort), onDismiss) {
        Column(Modifier.padding(top = 12.dp).selectableGroup()) {
            for ((option, label) in listOf(SongSort.Title to R.string.music_sort_title, SongSort.Artist to R.string.music_sort_artist, SongSort.Added to R.string.music_sort_added)) {
                val active = option == sort
                Row(
                    Modifier.fillMaxWidth().clip(RakShape.box).selectable(active, role = Role.RadioButton) { onSort(option) }.defaultMinSize(minHeight = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(label), Modifier.weight(1f), style = RakType.rowTitle, color = if (active) colors.primary else colors.ink)
                    if (active) Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = colors.primary)
                }
            }
        }
    }
}
