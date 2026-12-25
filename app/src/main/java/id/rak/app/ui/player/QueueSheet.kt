package id.rak.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.ui.components.DragHandle
import id.rak.app.ui.components.RakSheet
import id.rak.app.ui.components.SongRow
import id.rak.app.ui.components.rememberOrdered
import id.rak.app.ui.components.reordered
import id.rak.app.ui.components.rowActions
import id.rak.app.ui.files.title
import id.rak.app.ui.music.songsAndTime
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakSpace

/** What plays next. Songs change places at their handle and leave with a swipe to the side. */
@Composable
fun QueueSheet(state: PlayerUiState, onPlay: (index: Int) -> Unit, onMove: (from: Int, to: Int) -> Unit, onRemove: (id: String) -> Unit, onDismiss: () -> Unit) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (state.index - 1).coerceAtLeast(0))
    val ordered = rememberOrdered(state.queue, list, { it.id }, onMove = onMove)
    val order = ordered.rows
    RakSheet(
        stringResource(R.string.queue_title), onDismiss, subtitle = songsAndTime(order.size, order.sumOf { it.durationMs }),
        closeLabel = stringResource(R.string.queue_close),
    ) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp).testTag("queue"), list, contentPadding = PaddingValues(bottom = 16.dp)) {
            itemsIndexed(order, key = { _, song -> song.id }) { index, song ->
                QueueRow(
                    song, current = song.id == state.current.id, onPlay = { onPlay(state.queue.indexOfFirst { it.id == song.id }) }, onRemove = { onRemove(song.id) },
                    onUp = if (index > 0) ({ onMove(index, index - 1) }) else null,
                    onDown = if (index < order.lastIndex) ({ onMove(index, index + 1) }) else null,
                    handle = { DragHandle(ordered.reorder, song.id, song.title) }, modifier = reordered(ordered.reorder, song.id),
                )
            }
        }
    }
}

@Composable
private fun QueueRow(song: PlayerSong, current: Boolean, onPlay: () -> Unit, onRemove: () -> Unit, onUp: (() -> Unit)?, onDown: (() -> Unit)?, handle: @Composable RowScope.() -> Unit, modifier: Modifier) {
    val colors = LocalRakColors.current
    val swipe = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        swipe, modifier = modifier, onDismiss = { onRemove() },
        backgroundContent = {
            val end = swipe.dismissDirection == SwipeToDismissBoxValue.EndToStart
            Box(Modifier.fillMaxSize().background(colors.surfaceHigh).padding(horizontal = RakSpace.edge), if (end) Alignment.CenterEnd else Alignment.CenterStart) {
                Icon(painterResource(R.drawable.ic_playlist_remove), contentDescription = null, tint = colors.inkMuted)
            }
        },
    ) {
        SongRow(
            song.title, listOfNotNull(song.artist ?: stringResource(R.string.music_unknown_artist), song.album).joinToString(), if (song.durationMs > 0) Formatters.duration(song.durationMs) else "",
            song.cover, song.artwork, current, onPlay,
            Modifier.background(colors.surface).rowActions(onUp, onDown, stringResource(R.string.queue_remove), onRemove), trailing = handle,
        )
    }
}
