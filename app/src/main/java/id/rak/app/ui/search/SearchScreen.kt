package id.rak.app.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.data.db.SongEntity
import id.rak.app.data.files.FileEntry
import id.rak.app.ui.components.EmptyState
import id.rak.app.ui.components.FileRow
import id.rak.app.ui.components.Place
import id.rak.app.ui.components.RakTextButton
import id.rak.app.ui.components.SegmentRow
import id.rak.app.ui.components.canPreview
import id.rak.app.ui.components.latest
import id.rak.app.ui.files.SelectionHeader
import id.rak.app.ui.music.SongLine
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType

@Immutable
class SearchActions(
    val back: () -> Unit = {},
    val type: (String) -> Unit = {},
    val filterBy: (SearchFilter) -> Unit = {},
    val play: (songs: List<SongEntity>, start: Int) -> Unit = { _, _ -> },
    val songMenu: (SongEntity) -> Unit = {},
    val open: (FileEntry) -> Unit = {},
    val toggle: (FileEntry) -> Unit = {},
    val select: (Collection<FileEntry>) -> Unit = {},
    val clearSelection: () -> Unit = {},
    /** Shows a picture large, after a long press on it. */
    val preview: ((FileEntry) -> Unit)? = null,
    /** The folder a file lies in, by its shown name. */
    val folderOf: (FileEntry) -> String = { it.path.substringBeforeLast('/').substringAfterLast('/') },
)

/** Songs and files with one field. [text] is what stands in the field, [state] may still belong to an earlier text. */
@Composable
fun SearchScreen(text: String, filter: SearchFilter, state: SearchUiState, selection: Map<String, FileEntry>, current: String?, actions: SearchActions) {
    val keyboard = LocalSoftwareKeyboardController.current
    val selecting = selection.isNotEmpty()
    BackHandler(selecting, actions.clearSelection)
    Column(Modifier.fillMaxSize().imePadding()) {
        if (selecting) SelectionHeader(selection.values, onClear = actions.clearSelection, onAll = { actions.select(state.files) }) else SearchField(text, stringResource(R.string.search_hint), actions)
        SegmentRow(
            SearchFilter.entries.map { stringResource(it.label) }, filter.ordinal, { actions.filterBy(SearchFilter.entries[it]) },
            Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        )
        when {
            text.isBlank() -> EmptyState(stringResource(R.string.search_start_title), stringResource(R.string.search_start_body))
            // Results of an earlier text stay until the new ones are there: a list that vanishes on every letter flickers.
            state.songs.isEmpty() && state.files.isEmpty() -> if (state.text == text && !state.searching) EmptyState(stringResource(R.string.search_none_title), stringResource(R.string.search_none_body))
            else -> Results(filter, state, selection, current, actions, onLeave = { keyboard?.hide() })
        }
    }
}

private const val SONGS_FIRST = 5

@Composable
private fun Results(filter: SearchFilter, state: SearchUiState, selection: Map<String, FileEntry>, current: String?, actions: SearchActions, onLeave: () -> Unit) {
    val list = rememberLazyListState()
    val open = latest<FileEntry> { onLeave(); actions.open(it) }
    val toggle = latest<FileEntry> { onLeave(); actions.toggle(it) }
    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) onLeave() }
    LaunchedEffect(state.text, filter) { list.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize().testTag("results"), list, contentPadding = PaddingValues(bottom = 20.dp)) {
        if (state.songs.isNotEmpty()) {
            // Many songs must not push the files out of sight.
            val shown = if (filter == SearchFilter.All && state.files.isNotEmpty()) state.songs.take(SONGS_FIRST) else state.songs
            item(key = "songs") { Heading(R.string.music_tab_songs) }
            itemsIndexed(shown, key = { _, song -> "song:${song.id}" }, contentType = { _, _ -> "song" }) { index, song ->
                SongLine(song, song.path == current, actions.songMenu, { onLeave(); actions.play(state.songs, index) }, Modifier.animateItem(), place = Place.of(index, shown.size))
            }
            if (shown.size < state.songs.size) item(key = "more songs") {
                RakTextButton(stringResource(R.string.search_all_songs, Formatters.count(state.songs.size)), { actions.filterBy(SearchFilter.Music) }, Modifier.padding(horizontal = 12.dp))
            }
        }
        if (state.files.isNotEmpty()) {
            item(key = "files") { Heading(R.string.tab_files) }
            itemsIndexed(state.files, key = { _, entry -> entry.path }, contentType = { _, _ -> "file" }) { index, entry ->
                val folder = actions.folderOf(entry)
                val meta = if (entry.isDirectory) stringResource(R.string.search_folder_in, folder) else stringResource(R.string.search_file_in, Formatters.size(entry.size), folder)
                FileRow(
                    entry, meta, entry.path in selection, selection.isNotEmpty(), onOpen = { open(entry) }, onSelect = { toggle(entry) },
                    stringResource(R.string.action_select), Modifier.animateItem(), longPress = true,
                    onPreview = actions.preview?.takeIf { entry.canPreview && selection.isEmpty() }?.let { show -> { onLeave(); show(entry) } },
                    place = Place.of(index, state.files.size),
                )
            }
        }
    }
}

@Composable
private fun Heading(label: Int) = Text(
    stringResource(label), Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 20.dp, bottom = 8.dp).semantics { heading() }, style = RakType.section,
)

@Composable
internal fun SearchField(text: String, hint: String, actions: SearchActions) {
    val colors = LocalRakColors.current
    val focus = remember { FocusRequester() }
    var asked by rememberSaveable { mutableStateOf(false) } // coming back from a result must not raise the keyboard again
    LaunchedEffect(Unit) { if (!asked) { asked = true; focus.requestFocus() } }
    val keyboard = LocalSoftwareKeyboardController.current
    val field = rememberTextFieldState(text)
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect { actions.type(it) } }
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp).clip(RakShape.full).background(colors.surfaceHigh).defaultMinSize(minHeight = 60.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(actions.back, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back)) }
        BasicTextField(
            field,
            Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).padding(horizontal = 4.dp).focusRequester(focus).semantics { contentDescription = hint }.testTag("search-field"),
            textStyle = RakType.body.copy(color = colors.ink), lineLimits = TextFieldLineLimits.SingleLine, cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search), onKeyboardAction = { keyboard?.hide() },
            decorator = { input ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (field.text.isEmpty()) Text(hint, color = colors.inkMuted, style = RakType.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    input()
                }
            },
        )
        if (field.text.isNotEmpty()) {
            IconButton({ field.clearText(); focus.requestFocus() }, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.search_clear)) }
        }
    }
}
