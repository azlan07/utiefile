package id.rak.app.ui.player

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.data.music.Lyrics
import id.rak.app.ui.components.text
import id.rak.app.ui.theme.RakType
import kotlinx.coroutines.delay

/** Lyrics in the place of the cover. They follow the song until a finger moves them, and take up again a moment later. */
@Composable
fun LyricsPane(state: LyricsState, position: () -> Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    when (state) {
        LyricsState.Reading -> Box(modifier)
        is LyricsState.Missing -> Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
            Text(stringResource(R.string.lyrics_none_title), Modifier.semantics { heading() }, style = RakType.sheetTitle)
            Text(
                state.expected?.let { stringResource(R.string.lyrics_none_body, it) } ?: stringResource(R.string.lyrics_other_app), Modifier.padding(top = 8.dp),
                style = RakType.body, color = Color.White.copy(alpha = 0.88f),
            )
        }
        is LyricsState.Ready -> Lines(state.lyrics, position, onSeek, modifier)
    }
}

@Composable
private fun Lines(lyrics: Lyrics, position: () -> Long, onSeek: (Long) -> Unit, modifier: Modifier) {
    val read by rememberUpdatedState(position)
    val current by remember(lyrics) { derivedStateOf { lyrics.lineAt(read()) } }
    val list = remember(lyrics) { LazyListState(firstVisibleItemIndex = lyrics.lineAt(read()).coerceAtLeast(0)) }
    if (lyrics.timed) Follow(list, current)
    BoxWithConstraints(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.12f to Color.Black, 0.88f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            },
    ) {
        // The first and the last line can stand in the middle too.
        val edge = if (lyrics.timed) maxHeight / 2 - 24.dp else 24.dp
        LazyColumn(Modifier.fillMaxSize().testTag("lyrics"), list, contentPadding = PaddingValues(vertical = edge)) {
            itemsIndexed(lyrics.lines) { index, line ->
                val now = index == current
                val strength by animateFloatAsState(if (now || !lyrics.timed) 1f else 0.62f, label = "line")
                val seek = if (lyrics.timed) Modifier.clickable(onClickLabel = stringResource(R.string.lyrics_play_from_here)) { onSeek(line.atMs) } else Modifier
                Text(
                    line.text.ifEmpty { "\u266A".takeIf { lyrics.timed } ?: "" },
                    Modifier.fillMaxWidth().then(seek).semantics { if (lyrics.timed) selected = now }.defaultMinSize(minHeight = if (lyrics.timed) 48.dp else 24.dp).wrapContentHeight().padding(vertical = 4.dp),
                    style = if (lyrics.timed) RakType.sheetTitle else RakType.body, color = Color.White.copy(alpha = strength),
                )
            }
        }
    }
}

private const val BROWSING_MILLIS = 3_000L

@Composable
private fun Follow(list: LazyListState, current: Int) {
    val dragged by list.interactionSource.collectIsDraggedAsState()
    var browsedAt by remember { mutableLongStateOf(0) }
    LaunchedEffect(dragged) { if (dragged) browsedAt = Long.MAX_VALUE else if (browsedAt > 0) browsedAt = SystemClock.uptimeMillis() }
    LaunchedEffect(current, browsedAt) {
        if (browsedAt == Long.MAX_VALUE) return@LaunchedEffect
        if (browsedAt > 0) delay(browsedAt + BROWSING_MILLIS - SystemClock.uptimeMillis())
        list.animateScrollToItem(current.coerceAtLeast(0)) // the padding puts it in the middle
    }
}
