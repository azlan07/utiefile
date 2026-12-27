package id.rak.app.ui.immich

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.data.cloud.immich.ImmichAlbum
import id.rak.app.data.cloud.immich.ImmichApi
import id.rak.app.data.cloud.immich.ImmichLink
import id.rak.app.data.cloud.immich.ImmichTrouble
import id.rak.app.data.cloud.immich.Shot
import id.rak.app.ui.components.AlbumWidth
import id.rak.app.ui.components.CornerButton
import id.rak.app.ui.components.EmptyState
import id.rak.app.ui.components.SegmentRow
import id.rak.app.ui.components.fades
import id.rak.app.ui.components.sideways
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType
import kotlinx.coroutines.flow.distinctUntilChanged

enum class ImmichTab { Photos, Albums }

@Immutable
class ImmichActions(
    val back: () -> Unit = {},
    val settings: () -> Unit = {},
    val openTab: (ImmichTab) -> Unit = {},
    val openAlbum: (ImmichAlbum) -> Unit = {},
    /** By its place over all months. */
    val view: (Int) -> Unit = {},
    /** The months that are on screen. */
    val show: (Set<String>) -> Unit = {},
    val refresh: () -> Unit = {},
    /** Null in an album: where uploads go is chosen in the settings. */
    val upload: (() -> Unit)? = null,
    val fix: (ImmichTrouble) -> Unit = {},
)

private data class ImmichPage(val state: ImmichUiState, val tab: ImmichTab) {
    private val known get() = if (tab == ImmichTab.Photos) state.months else state.albums
    /** Another one of these is worth a movement. */
    val look get() = listOf(tab, known == null, known?.isEmpty(), if (known == null) state.trouble else null)
}

/** [album] is the name of the one album that is shown, or null for the whole library with its tabs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImmichScreen(state: ImmichUiState, link: ImmichLink, tab: ImmichTab, album: String?, actions: ImmichActions) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Header(state, link, tab, album, actions)
            val known = if (tab == ImmichTab.Photos) state.months else state.albums
            if (known != null) state.trouble?.let { TroubleCard(it, actions.fix, Modifier.padding(bottom = 8.dp)) }
            PullToRefreshBox(state.refreshing && known != null, actions.refresh, Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    ImmichPage(state, tab), Modifier.fillMaxSize(), contentKey = { it.look }, label = "page",
                    transitionSpec = { if (targetState.tab == initialState.tab) fades() else sideways(targetState.tab > initialState.tab) },
                ) { (state, tab) -> val known = if (tab == ImmichTab.Photos) state.months else state.albums; when {
                    known == null -> state.trouble.let { if (it == null) LoadingGrid() else Box { TroubleCard(it, actions.fix) } } // the box keeps the card from filling the page
                    known.isEmpty() -> EmptyState(stringResource(if (tab == ImmichTab.Photos) R.string.immich_empty_title else R.string.immich_no_albums_title), stringResource(if (tab == ImmichTab.Photos) R.string.immich_empty_body else R.string.immich_no_albums_body))
                    tab == ImmichTab.Photos -> Timeline(state, actions)
                    else -> Albums(state.albums.orEmpty(), actions.openAlbum)
                } }
            }
        }
        if (actions.upload != null) CornerButton(R.drawable.ic_upload, stringResource(R.string.immich_upload_from_phone), actions.upload, Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 16.dp))
    }
}

@Composable
private fun Header(state: ImmichUiState, link: ImmichLink, tab: ImmichTab, album: String?, actions: ImmichActions) = Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        IconButton(actions.back, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back)) }
        if (album == null) IconButton(actions.settings, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.immich_settings_title)) }
    }
    Text(
        album ?: stringResource(R.string.immich), Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 4.dp).semantics { heading() },
        style = RakType.displayTitle, maxLines = 2, overflow = TextOverflow.Ellipsis,
    )
    val how = link.short?.let { stringResource(it) }
    val count = state.months?.let { stringResource(R.string.immich_count, Formatters.count(state.count)) }
    val line = listOfNotNull(count, how).joinToString().replaceFirstChar { it.uppercase() }
    Text(line, Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 2.dp, bottom = 8.dp), style = RakType.rowMeta, color = LocalRakColors.current.inkMuted)
    if (album == null) SegmentRow(
        listOf(stringResource(R.string.immich_photos), stringResource(R.string.immich_albums)), tab.ordinal, { actions.openTab(ImmichTab.entries[it]) },
        Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 4.dp, bottom = 4.dp),
    )
}

private val columns = GridCells.Adaptive(100.dp)
private val gap = Arrangement.spacedBy(3.dp)
private val edges = PaddingValues(start = RakSpace.edge, end = RakSpace.edge, bottom = 96.dp)

@Composable
private fun Timeline(state: ImmichUiState, actions: ImmichActions) {
    val grid = rememberLazyGridState()
    val months = state.months.orEmpty()
    val current by rememberUpdatedState(months)
    LaunchedEffect(grid) { snapshotFlow { grid.monthsIn(current) }.distinctUntilChanged().collect { actions.show(it) } }
    // Whoever leafs far through the viewer finds the list there when it closes.
    val viewing = state.viewing
    LaunchedEffect(viewing) { if (viewing != null) grid.follow(state, viewing) }
    LazyVerticalGrid(columns, Modifier.fillMaxSize().testTag("timeline"), grid, edges, verticalArrangement = gap, horizontalArrangement = gap) {
        months.forEachIndexed { index, month ->
            item(key = month.key, span = { GridItemSpan(maxLineSpan) }, contentType = "month") {
                Text(Formatters.month(month.key), Modifier.padding(top = 20.dp, bottom = 8.dp).semantics { heading() }, style = RakType.section)
            }
            items(month.count, key = { "${month.key}/$it" }, contentType = { "shot" }) { shot ->
                ShotCell(month.shots?.getOrNull(shot)) { actions.view(state.placeOf(index, shot)) }
            }
        }
    }
}

private suspend fun LazyGridState.follow(state: ImmichUiState, place: Int) {
    val (month, _) = state.at(place) ?: return
    val before = state.months.orEmpty().takeWhile { it !== month }
    val key = "${month.key}/${place - before.sumOf { it.count }}"
    if (layoutInfo.visibleItemsInfo.none { it.key == key }) scrollToItem(place + before.size + 1) // every month has a heading
}

/** From the keys, because counting through the months for every frame would be slow. */
private fun LazyGridState.monthsIn(months: List<Month>): Set<String> {
    if (months.isEmpty()) return emptySet()
    return layoutInfo.visibleItemsInfo.mapTo(LinkedHashSet()) { (it.key as String).substringBefore('/') }
}

@Composable
internal fun ShotCell(shot: Shot?, onClick: () -> Unit) {
    val colors = LocalRakColors.current
    val cell = Modifier.fillMaxWidth().aspectRatio(1f).clip(RakShape.tile).background(colors.surfaceHigh)
    if (shot == null) return Box(cell)
    val spoken = stringResource(if (shot.isVideo) R.string.immich_video_spoken else R.string.immich_photo_spoken, Formatters.date(shot.takenAt))
    Box(cell.clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = spoken }) {
        AsyncImage(ImmichApi.thumbnail(shot.id), contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (shot.isVideo) Row(
            Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(RakShape.tile).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(painterResource(R.drawable.ic_play_arrow_fill), contentDescription = null, Modifier.size(14.dp), tint = Color.White)
            shot.seconds?.let { Text(Formatters.duration(it * 1_000L), color = Color.White, style = RakType.barLabel) }
        }
    }
}

/** Round where the picture is, and hardly where the text is, which would lose a corner. */
private val AlbumShape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 2.dp, bottomEnd = 2.dp)

@Composable
private fun Albums(albums: List<ImmichAlbum>, onOpen: (ImmichAlbum) -> Unit) = LazyVerticalGrid(
    GridCells.Adaptive(AlbumWidth), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = RakSpace.edge, end = RakSpace.edge, top = 16.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    items(albums, key = { it.id }) { album ->
        val colors = LocalRakColors.current
        Column(Modifier.clip(AlbumShape).clickable(role = Role.Button) { onOpen(album) }) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RakShape.box).background(colors.surfaceHigh), contentAlignment = Alignment.Center) {
                val cover = album.albumThumbnailAssetId
                if (cover == null) Icon(painterResource(R.drawable.ic_photo_library_fill), contentDescription = null, tint = colors.inkMuted)
                else AsyncImage(ImmichApi.thumbnail(cover), contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Text(album.albumName.ifBlank { stringResource(R.string.immich_album_unnamed) }, Modifier.padding(top = 8.dp), style = RakType.rowTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.immich_count, Formatters.count(album.assetCount)), style = RakType.rowMeta, color = colors.inkMuted)
        }
    }
}

@Composable
private fun LoadingGrid() = LazyVerticalGrid(columns, Modifier.fillMaxSize(), contentPadding = edges, verticalArrangement = gap, horizontalArrangement = gap, userScrollEnabled = false) {
    item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.padding(top = 24.dp, bottom = 12.dp).size(140.dp, 20.dp).clip(RakShape.tile).background(LocalRakColors.current.surfaceHigh)) }
    items(12) { ShotCell(null) { } }
}
