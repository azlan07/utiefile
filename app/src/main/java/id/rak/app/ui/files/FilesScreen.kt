package id.rak.app.ui.files

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.core.FileKind
import id.rak.app.core.Formatters
import id.rak.app.data.cloud.drive.isInDrive
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.FolderView
import id.rak.app.data.files.SortBy
import id.rak.app.ui.components.Collapsing
import id.rak.app.ui.components.CollapsingTitle
import id.rak.app.ui.components.CornerButton
import id.rak.app.ui.components.EmptyState
import id.rak.app.ui.components.FileCell
import id.rak.app.ui.components.FileRow
import id.rak.app.ui.components.Place
import id.rak.app.ui.components.PlayAllButton
import id.rak.app.ui.components.ScreenColumn
import id.rak.app.ui.components.SegmentRow
import id.rak.app.ui.components.canPreview
import id.rak.app.ui.components.fades
import id.rak.app.ui.components.latest
import id.rak.app.ui.components.popIn
import id.rak.app.ui.components.popOut
import id.rak.app.ui.components.rememberCollapsingTitle
import id.rak.app.ui.components.text
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakMotion
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType
import id.rak.app.ui.theme.hasLargeText
import kotlinx.coroutines.delay

/** The File tab before access was given. */
@Composable
fun FilesAccessScreen(blocked: Boolean, onGrant: () -> Unit) {
    ScreenColumn(stringResource(R.string.tab_files)) {
        EmptyState(
            stringResource(R.string.files_access_title),
            stringResource(if (blocked) R.string.permission_blocked else R.string.files_access_body),
            action = stringResource(R.string.action_grant_files),
            onAction = onGrant,
        )
    }
}

/** Everything a folder screen can ask for. */
@Immutable
class FolderActions(
    val open: (FileEntry) -> Unit = {},
    val goTo: (path: String) -> Unit = {},
    val back: (() -> Unit)? = null,
    val sortBy: (SortBy) -> Unit = {},
    val toggleGrid: () -> Unit = {},
    val toggleHidden: () -> Unit = {},
    val create: () -> Unit = {},
    val openTrash: () -> Unit = {},
    val toggle: (FileEntry) -> Unit = {},
    val select: (Collection<FileEntry>) -> Unit = {},
    val clearSelection: () -> Unit = {},
    val childCount: suspend (FileEntry) -> Int? = { null },
    /** Plays every song in this folder, in the order shown or shuffled. */
    val playFolder: (shuffled: Boolean) -> Unit = {},
    val search: (() -> Unit)? = null,
    /** Shows a picture large, after a long press on it. Null where pictures would have to be fetched first. */
    val preview: ((FileEntry) -> Unit)? = null,
    /** Only in Drive. */
    val refresh: () -> Unit = {},
    val signIn: () -> Unit = {},
)

/** [show] is a file to scroll to and to point out once. */
@Composable
fun FolderScreen(state: FilesUiState, selection: Map<String, FileEntry>, picking: Boolean, actions: FolderActions, show: String? = null) {
    val entries = (state.content as? FolderContent.Ready)?.entries.orEmpty()
    val selecting = selection.isNotEmpty()
    var sorting by rememberSaveable { mutableStateOf(false) }
    BackHandler(selecting, actions.clearSelection)
    val title = rememberCollapsingTitle()
    val short = entries.size < FEW
    LaunchedEffect(short) { if (short) title.show() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().nestedScroll(title.connection)) {
            AnimatedContent(selecting, transitionSpec = { fades() }, label = "header") { isSelecting ->
                if (isSelecting) {
                    SelectionHeader(selection.values, onClear = actions.clearSelection, onAll = { actions.select(entries) })
                } else {
                    FolderHeader(state, entries, title, actions)
                }
            }
            LocationRow(state, onCrumb = actions.goTo, onSort = { sorting = true })
            state.drive?.let { DriveBanner(it, actions) }
            Refreshable(state.drive, actions.refresh, Modifier.weight(1f)) {
                AnimatedContent(state, Modifier.fillMaxSize(), contentKey = { it.look }, transitionSpec = { fades() }, label = "content") { state -> when (state.content) {
                    FolderContent.Loading -> LoadingRows()
                    FolderContent.Missing -> FolderMessage(R.string.folder_missing_title, R.string.folder_missing_body)
                    FolderContent.Unreadable -> FolderMessage(R.string.folder_unreadable_title, R.string.folder_unreadable_body)
                    FolderContent.KeptByAndroid -> FolderMessage(R.string.folder_android_title, R.string.folder_android_body)
                    FolderContent.OutOfReach -> EmptyState(
                        stringResource(R.string.drive_unreachable_title), stringResource(R.string.drive_unreachable_body), action = stringResource(R.string.action_try_again), onAction = actions.refresh,
                    )
                    is FolderContent.Ready -> when {
                        state.content.entries.isEmpty() && state.summary != null -> FolderMessage(R.string.group_empty_title, R.string.group_empty_body)
                        state.content.entries.isEmpty() -> FolderMessage(R.string.folder_empty_title, if (state.drive == null) R.string.folder_empty_body else R.string.drive_empty_body)
                        state.view.grid -> FileGrid(state.content.entries, selection, actions, show, playable = state.summary == null)
                        else -> FileList(state.content.entries, selection, actions, show, state.durations, playable = state.summary == null)
                    }
                } }
            }
        }
        AnimatedVisibility(
            !selecting && !picking && !title.goingDown && state.summary == null && state.content is FolderContent.Ready, Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 16.dp), popIn, popOut,
        ) {
            CornerButton(R.drawable.ic_add, stringResource(if (state.drive == null) R.string.action_create else R.string.drive_create), actions.create)
        }
    }
    if (sorting) SortSheet(state.view, actions.sortBy, onDismiss = { sorting = false })
}

/** So few rows always leave room for the large title. */
private const val FEW = 5

/** What fills the page. Only when this changes is there something to fade; a longer list moves its own rows. */
private val FilesUiState.look: Any get() = if (content is FolderContent.Ready) (if (content.entries.isEmpty()) "empty" else if (view.grid) "grid" else "list") else content

@Composable
private fun FolderHeader(state: FilesUiState, entries: List<FileEntry>, title: CollapsingTitle, actions: FolderActions) {
    var menu by remember { mutableStateOf(false) }
    val name = state.here.label?.text() ?: state.here.name
    val small by remember { derivedStateOf { title.gone > 0.6f } }
    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (actions.back != null) {
                IconButton(actions.back, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back)) }
            }
            Box(Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).padding(start = if (actions.back == null) 12.dp else 4.dp, end = 4.dp), contentAlignment = Alignment.CenterStart) {
                // By its full name, or the row around it offers one that slides.
                androidx.compose.animation.AnimatedVisibility(small, enter = fadeIn(RakMotion.fade()), exit = fadeOut(RakMotion.leave())) {
                    Text(name, Modifier.semantics { heading() }, style = RakType.section, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            actions.search?.let { IconButton(it, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_search), stringResource(if (state.drive == null) R.string.search_hint else R.string.drive_search)) } }
            IconButton(actions.toggleGrid, Modifier.size(48.dp)) {
                if (state.view.grid) Icon(painterResource(R.drawable.ic_view_list), stringResource(R.string.action_list))
                else Icon(painterResource(R.drawable.ic_grid_view), stringResource(R.string.action_grid))
            }
            Box {
                IconButton({ menu = true }, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.action_folder_menu)) }
                DropdownMenu(menu, { menu = false }, shape = RakShape.box, containerColor = LocalRakColors.current.surface) {
                    if (entries.isNotEmpty()) MenuItem(R.string.action_select_all, R.drawable.ic_select_all) { menu = false; actions.select(entries) }
                    if (state.drive != null) {
                        MenuItem(R.string.action_refresh, R.drawable.ic_refresh) { menu = false; actions.refresh() }
                    } else {
                        MenuItem(R.string.menu_show_hidden, if (state.showHidden) R.drawable.ic_check_box else R.drawable.ic_check_box_outline_blank) { menu = false; actions.toggleHidden() }
                        MenuItem(R.string.trash_title, R.drawable.ic_delete) { menu = false; actions.openTrash() }
                    }
                }
            }
        }
        Collapsing(title) {
            Text(
                name, Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp).then(if (small) Modifier.clearAndSetSemantics { } else Modifier.semantics { heading() }).testTag("folder-title"),
                style = RakType.displayTitle, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        val roots = state.volumes
        if (roots.size > 1 && state.crumbs.size == 1) {
            SegmentRow(
                roots.map { it.label(roots).text() }, roots.indexOfFirst { it.path == state.here.path },
                onSelect = { actions.goTo(roots[it].path) }, Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp),
            )
        }
    }
}

@Composable
private fun MenuItem(label: Int, icon: Int, onClick: () -> Unit) =
    DropdownMenuItem({ Text(stringResource(label), style = RakType.segment) }, onClick, leadingIcon = { Icon(painterResource(icon), contentDescription = null) })

@Composable
internal fun SelectionHeader(selected: Collection<FileEntry>, onClear: () -> Unit, onAll: () -> Unit) {
    val colors = LocalRakColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 12.dp)
            .clip(RakShape.selectionHeader)
            .background(colors.primary)
            .defaultMinSize(minHeight = 92.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClear, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.action_stop_selecting), tint = colors.onPrimary) }
        Column(Modifier.weight(1f).padding(horizontal = 4.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.count_selected, Formatters.count(selected.size)), color = colors.onPrimary, style = RakType.sheetTitle)
            // The size of a folder is not known without walking through it, so it would be a wrong number here.
            val size = if (selected.any { it.isDirectory }) countOf(selected).text() else Formatters.size(selected.sumOf { it.size })
            Text(size, color = colors.onPrimary, style = RakType.rowMeta)
        }
        Box(
            Modifier.clip(RakShape.full).clickable(role = Role.Button, onClick = onAll).defaultMinSize(minHeight = 48.dp).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.action_select_all), color = colors.onPrimary, style = RakType.button) }
    }
}

@Composable
private fun LocationRow(state: FilesUiState, onCrumb: (String) -> Unit, onSort: () -> Unit) {
    val colors = LocalRakColors.current
    val location = stringResource(R.string.location)
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp).defaultMinSize(minHeight = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        val scroll = rememberScrollState()
        LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) } // the end of the path matters most
        if (state.summary != null) Text(state.summary.text(), Modifier.weight(1f).padding(horizontal = 8.dp), style = RakType.crumb, color = colors.inkMuted)
        else Row(Modifier.weight(1f).horizontalScroll(scroll).semantics { contentDescription = location }, verticalAlignment = Alignment.CenterVertically) {
            state.crumbs.forEachIndexed { index, crumb ->
                val last = index == state.crumbs.lastIndex
                if (index > 0) Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, Modifier.size(20.dp), tint = colors.inkMuted)
                Box(
                    Modifier
                        .clip(RakShape.segment)
                        .then(if (last) Modifier else Modifier.clickable(role = Role.Button) { onCrumb(crumb.path) })
                        .defaultMinSize(minHeight = 48.dp).padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        crumb.label?.text() ?: crumb.name, maxLines = 1,
                        color = if (last) colors.ink else colors.inkMuted, style = if (last) RakType.crumbHere else RakType.crumb,
                    )
                }
            }
        }
        val order = stringResource(state.view.sort.label)
        val spoken = stringResource(R.string.sort_button, order, stringResource(state.view.directionLabel))
        Row(
            Modifier
                .clip(RakShape.segment)
                .clickable(role = Role.Button, onClick = onSort)
                .semantics { contentDescription = spoken }
                .defaultMinSize(minHeight = 48.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(order, Modifier.clearAndSetSemantics { }, color = colors.inkMuted, style = RakType.crumb, maxLines = 1)
            Icon(painterResource(R.drawable.ic_sort), contentDescription = null, Modifier.size(20.dp), tint = colors.inkMuted)
        }
    }
}

private val listPadding = PaddingValues(bottom = 88.dp) // the last row stays reachable next to the create button

@Composable
private fun FileList(entries: List<FileEntry>, selection: Map<String, FileEntry>, actions: FolderActions, show: String?, durations: Map<String, Long>, playable: Boolean) {
    val list = rememberLazyListState()
    val open = latest(actions.open)
    val toggle = latest(actions.toggle)
    val songs = remember(entries, playable) { playable && entries.any { it.isSong } }
    val before = if (songs) 1 else 0 // the play button is a row of the list too
    val gesture = Modifier.selectGesture(entries, selection, actions, list) { at ->
        list.layoutInfo.visibleItemsInfo.firstOrNull { at.y >= it.offset && at.y < it.offset + it.size }?.let { it.index - before }?.takeIf { it >= 0 }
    }
    val pointedOut = rememberPointedOut(show, entries) { list.scrollToItem((it + before - 2).coerceAtLeast(0)) }
    StaysAtTop(entries, atTop = { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0 }) { list.requestScrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize().testTag("files").then(gesture), list, contentPadding = listPadding) {
        if (songs) item(key = PLAY, contentType = PLAY) { PlayFolder(actions, Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 8.dp, bottom = 12.dp)) }
        itemsIndexed(entries, key = { _, entry -> entry.path }, contentType = { _, _ -> "file" }) { index, entry ->
            FileRow(
                entry, metaOf(entry, durations[entry.path], actions.childCount), entry.path in selection, selection.isNotEmpty(),
                onOpen = { open(entry) }, onSelect = { toggle(entry) }, stringResource(R.string.action_select), Modifier.animateItem(),
                pointedOut = entry.path == pointedOut, onPreview = actions.previewOf(entry, selection.isNotEmpty()), place = Place.of(index, entries.size),
            )
        }
    }
}

@Composable
private fun FileGrid(entries: List<FileEntry>, selection: Map<String, FileEntry>, actions: FolderActions, show: String?, playable: Boolean) {
    val grid = rememberLazyGridState()
    val open = latest(actions.open)
    val toggle = latest(actions.toggle)
    val songs = remember(entries, playable) { playable && entries.any { it.isSong } }
    val before = if (songs) 1 else 0
    val gesture = Modifier.selectGesture(entries, selection, actions, grid) { at ->
        grid.layoutInfo.visibleItemsInfo.firstOrNull {
            at.y >= it.offset.y && at.y < it.offset.y + it.size.height && at.x >= it.offset.x && at.x < it.offset.x + it.size.width
        }?.let { it.index - before }?.takeIf { it >= 0 }
    }
    val pointedOut = rememberPointedOut(show, entries) { grid.scrollToItem(it + before) }
    StaysAtTop(entries, atTop = { grid.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset == 0 }) { grid.requestScrollToItem(0) }
    LazyVerticalGrid(
        GridCells.Adaptive(if (hasLargeText()) 140.dp else 100.dp), Modifier.fillMaxSize().testTag("files").then(gesture), grid,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 88.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (songs) item(key = PLAY, span = { GridItemSpan(maxLineSpan) }, contentType = PLAY) { PlayFolder(actions, Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) }
        itemsIndexed(entries, key = { _, entry -> entry.path }, contentType = { _, _ -> "file" }) { _, entry ->
            FileCell(
                entry, entry.path in selection, selection.isNotEmpty(),
                onOpen = { open(entry) }, onSelect = { toggle(entry) }, stringResource(R.string.action_select), Modifier.animateItem(),
                pointedOut = entry.path == pointedOut, onPreview = actions.previewOf(entry, selection.isNotEmpty()),
            )
        }
    }
}

private const val PLAY = "play"

/** Once files are being selected, a long press on a picture selects like on every other file. */
private fun FolderActions.previewOf(entry: FileEntry, selecting: Boolean): (() -> Unit)? = preview?.takeIf { entry.canPreview && !selecting }?.let { { it(entry) } }

internal val FileEntry.isSong get() = !isDirectory && kind == FileKind.Audio

@Composable
private fun PlayFolder(actions: FolderActions, modifier: Modifier) =
    PlayAllButton(stringResource(R.string.action_play_folder), { actions.playFolder(false) }, { actions.playFolder(true) }, modifier)

/** A list holds on to the row at its top, so a new file before it would go in unseen. Whoever looks at the top wants to see the top. */
@Composable
private fun StaysAtTop(entries: List<FileEntry>, atTop: () -> Boolean, toTop: () -> Unit) {
    val first = entries.firstOrNull()?.path
    val before = remember { arrayOf(first) }
    if (before[0] == first) return
    if (Snapshot.withoutReadObservation(atTop)) SideEffect(toTop)
    before[0] = first
}

/** Scrolls to [show] as soon as it is there, and lights it up for a moment. Not again when coming back to this folder. */
@Composable
private fun rememberPointedOut(show: String?, entries: List<FileEntry>, scrollTo: suspend (index: Int) -> Unit): String? {
    var done by rememberSaveable { mutableStateOf(show == null) }
    var lit by remember { mutableStateOf<String?>(null) }
    val index = remember(show, entries) { entries.indexOfFirst { it.path == show } }
    LaunchedEffect(index >= 0) {
        if (done || index < 0) return@LaunchedEffect
        done = true
        scrollTo(index)
        lit = show
        delay(1_800)
        lit = null
    }
    return lit
}

/** What was selected before the finger went down stays selected; the range follows the finger both ways. */
@Composable
private fun Modifier.selectGesture(
    entries: List<FileEntry>, selection: Map<String, FileEntry>, actions: FolderActions, scroll: ScrollableState, itemAt: (Offset) -> Int?,
): Modifier {
    var before by remember { mutableStateOf(emptyList<FileEntry>()) }
    return dragSelect(
        scroll, itemAt,
        onStart = { index ->
            before = selection.values.toList()
            val entry = entries.getOrNull(index)
            val show = entry?.let { actions.previewOf(it, before.isNotEmpty()) }
            show?.invoke() ?: entry?.let { actions.select(before + it) }
            entry != null && show == null
        },
        onReach = { from, to -> actions.select(before + entries.subList(minOf(from, to).coerceAtMost(entries.size), (maxOf(from, to) + 1).coerceAtMost(entries.size))) },
    )
}

/** "31,2 MB, 21 Des", "8,7 MB, 3:38" or "12 item". Counting happens per visible row, a folder with thousands of folders stays fast. */
@Composable
private fun metaOf(entry: FileEntry, duration: Long?, childCount: suspend (FileEntry) -> Int?): String {
    if (entry.isInDrive) return driveMetaOf(entry)
    if (!entry.isDirectory) return "${Formatters.size(entry.size)}, ${duration?.let(Formatters::duration) ?: Formatters.date(entry.modifiedAt)}"
    val count by produceState<Int?>(null, entry.path, entry.modifiedAt) { value = childCount(entry) }
    return count?.let { stringResource(R.string.count_items, Formatters.count(it)) } ?: Formatters.date(entry.modifiedAt)
}

@Composable
private fun FolderMessage(title: Int, body: Int) = EmptyState(stringResource(title), stringResource(body))

/** Most folders are there within a blink. Only slow ones get placeholders, everything else would flicker. */
@Composable
internal fun LoadingRows() {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(200); slow = true }
    if (!slow) return
    val fill = LocalRakColors.current.surfaceHigh
    Column(Modifier.clearAndSetSemantics { }) {
        repeat(8) { row ->
            Row(Modifier.height(68.dp).padding(horizontal = RakSpace.edge), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp, 48.dp).clip(RakShape.tile).background(fill))
                Column(Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size((120 + row * 37 % 90).dp, 14.dp).clip(RakShape.tile).background(fill))
                    Box(Modifier.size(84.dp, 12.dp).clip(RakShape.tile).background(fill))
                }
            }
        }
    }
}

internal val SortBy.label get() = when (this) {
    SortBy.Name -> R.string.sort_name
    SortBy.Date -> R.string.sort_date
    SortBy.Size -> R.string.sort_size
    SortBy.Type -> R.string.sort_type
}

internal val FolderView.directionLabel get() = when (sort) {
    SortBy.Name, SortBy.Type -> if (descending) R.string.sort_z_a else R.string.sort_a_z
    SortBy.Date -> if (descending) R.string.sort_new else R.string.sort_old
    SortBy.Size -> if (descending) R.string.sort_big else R.string.sort_small
}
