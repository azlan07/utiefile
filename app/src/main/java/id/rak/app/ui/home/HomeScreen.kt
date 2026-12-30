package id.rak.app.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import id.rak.app.data.db.SongEntity
import id.rak.app.data.music.Cover
import id.rak.app.data.music.PlayerColors
import id.rak.app.ui.components.Block
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.rak.app.R
import id.rak.app.core.FileKind
import id.rak.app.core.Formatters
import id.rak.app.data.files.FileEntry
import id.rak.app.data.storage.Space
import id.rak.app.ui.components.FadingText
import id.rak.app.ui.components.FileRow
import id.rak.app.ui.components.RakTextButton
import id.rak.app.ui.components.ShelfItem
import id.rak.app.ui.components.StorageShelf
import id.rak.app.ui.components.canPreview
import id.rak.app.ui.components.comesUp
import id.rak.app.ui.components.sampleShelf
import id.rak.app.ui.components.text
import id.rak.app.ui.components.yields
import id.rak.app.ui.files.label
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakMotion
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType
import id.rak.app.ui.theme.hasLargeText

/** [grantFiles] is null once the files may be read. Until then there is nothing to open. */
@Immutable
class HomeActions(
    val settings: () -> Unit = {},
    val search: () -> Unit = {},
    val openKind: (FileKind) -> Unit = {},
    val openFolder: (path: String?) -> Unit = {},
    /** To the folder a file lies in, with the file lit up. */
    val showInFolder: (FileEntry) -> Unit = {},
    val openTrash: () -> Unit = {},
    val openVault: () -> Unit = {},
    val openDrive: () -> Unit = {},
    val openImmich: () -> Unit = {},
    val clean: () -> Unit = {},
    val openShrink: () -> Unit = {},
    /** To choose what goes to another phone. */
    val openSend: () -> Unit = {},
    val openSound: () -> Unit = {},
    val openMusic: () -> Unit = {},
    /** Plays every song in no order. */
    val shuffleAll: () -> Unit = {},
    /** Goes on with this song, or stops it. */
    val resume: (SongEntity) -> Unit = {},
    /** The song heard last is playing right now. */
    val playing: Boolean = false,
    val colorsOf: suspend (Cover) -> PlayerColors? = { null },
    val openFile: (FileEntry) -> Unit = {},
    val preview: (FileEntry) -> Unit = {},
    val grantFiles: (() -> Unit)? = null,
)

@Composable
fun HomeScreen(viewModel: HomeViewModel, actions: HomeActions) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val allowed = actions.grantFiles == null
    LifecycleResumeEffect(viewModel, allowed) {
        viewModel.refresh(allowed)
        onPauseOrDispose { }
    }
    HomeContent(state, actions)
}

@Composable
internal fun HomeContent(state: HomeUiState?, actions: HomeActions) {
    val muted = LocalRakColors.current.inkMuted
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = RakSpace.edge, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.app_name), Modifier.weight(1f), style = RakType.brand)
            IconButton(actions.search, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_search), stringResource(R.string.search_hint)) }
            IconButton(actions.settings, Modifier.size(48.dp)) {
                Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings_title))
            }
        }
        Column(Modifier.padding(horizontal = RakSpace.edge)) {
            val (headline, detail) = when {
                state == null -> "" to "" // the lines keep their height, so nothing jumps
                state.space == null -> stringResource(R.string.home_unreadable) to stringResource(R.string.home_unreadable_body)
                else ->
                    stringResource(R.string.home_free, Formatters.size(state.space.free)) to
                        stringResource(R.string.home_used, usedLabel(state.space.used, state.space.total), Formatters.size(state.space.total))
            }
            FadingText(headline, RakType.displayTitle, Modifier.padding(top = 8.dp).semantics { heading() })
            FadingText(detail, RakType.body, Modifier.padding(top = 2.dp), muted)
            when {
                actions.grantFiles != null -> StorageShelf(sampleShelf(), Modifier.padding(top = 14.dp), labels = false)
                // An empty board while counting for the first time: made-up sizes would be a lie, and nothing may jump.
                else -> StorageShelf(state?.shelf.orEmpty().map { (kind, bytes) -> shelfItem(kind, bytes) }, Modifier.padding(top = 14.dp), actions.openKind, rises = true)
            }
            when {
                actions.grantFiles != null -> LineButton(stringResource(R.string.home_shelf_locked), R.drawable.ic_lock, actions.grantFiles)
                else -> LineButton(
                    state?.freeable?.takeIf { it >= WORTH_NAMING }?.let { stringResource(R.string.home_clean, Formatters.size(it)) } ?: stringResource(R.string.home_clean_unknown),
                    R.drawable.ic_mop, actions.clean,
                )
            }
        }
        if (actions.grantFiles == null) {
            state?.music?.let { music ->
                Column(Modifier.comesUp(1)) {
                    Heading(R.string.tab_music, stringResource(R.string.count_songs, Formatters.count(music.songs)))
                    MusicCard(music, actions)
                }
            }
            // Room is kept while nobody knows yet, so that nothing below jumps.
            if (state?.newest?.isEmpty() != true) Column(Modifier.comesUp(1)) {
                Heading(R.string.home_new)
                NewFiles(state?.newest, state?.volumes.orEmpty(), actions)
            }
            Column(Modifier.comesUp(2)) {
                Heading(R.string.home_features)
                Features(state, actions)
            }
            Column(Modifier.comesUp(3)) { Places(state, actions) }
            val recents = state?.recents.orEmpty()
            if (recents.isNotEmpty()) Column(Modifier.comesUp(4)) { Recents(recents, actions.openFile, actions.preview) }
        }
    }
}

private const val WORTH_NAMING = 1_000_000L

@Composable
private fun shelfItem(kind: FileKind, bytes: Long): ShelfItem {
    val name = stringResource(kind.label)
    return ShelfItem(kind, name, Formatters.size(bytes), bytes, spokenName = if (kind == FileKind.App) stringResource(R.string.home_app_spoken) else name)
}

/** [aside] stands at the other end of the line. */
@Composable
private fun Heading(text: Int, aside: String? = null) = Row(Modifier.fillMaxWidth().padding(start = RakSpace.edge, end = RakSpace.edge, top = 28.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
    Text(stringResource(text), Modifier.weight(1f).semantics { heading() }, style = RakType.section)
    if (aside != null) Text(aside, style = RakType.rowMeta, color = LocalRakColors.current.inkMuted)
}

/** One line that leads somewhere. */
@Composable
private fun LineButton(text: String, icon: Int, onClick: () -> Unit) {
    val colors = LocalRakColors.current
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .yields(source)
            .clip(RakShape.action)
            .background(colors.surfaceHigh)
            .clickable(role = Role.Button, interactionSource = source, onClick = onClick)
            .defaultMinSize(minHeight = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null)
        Box(Modifier.weight(1f).padding(horizontal = 12.dp)) { FadingText(text, RakType.segment) }
        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = colors.inkMuted)
    }
}

@Composable
private fun Recents(files: List<FileEntry>, onOpen: (FileEntry) -> Unit, onPreview: (FileEntry) -> Unit) {
    var all by rememberSaveable { mutableStateOf(false) }
    Heading(R.string.home_recent)
    val more = files.drop(FEW)
    Block {
        Rows(files.take(FEW), onOpen, onPreview)
        AnimatedVisibility(all && more.isNotEmpty(), enter = expandVertically(RakMotion.page()) + fadeIn(RakMotion.appear()), exit = shrinkVertically(RakMotion.page()) + fadeOut(RakMotion.leave())) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { Rows(more, onOpen, onPreview) }
        }
    }
    if (more.isEmpty()) return
    RakTextButton(if (all) stringResource(R.string.home_recent_less) else stringResource(R.string.home_recent_more, more.size), { all = !all }, Modifier.padding(horizontal = 12.dp))
}

/** Home sums up. The rest is one tap away. */
private const val FEW = 5

@Composable
private fun Rows(files: List<FileEntry>, onOpen: (FileEntry) -> Unit, onPreview: (FileEntry) -> Unit) {
    for (file in files) key(file.path) {
        FileRow(file, "${Formatters.size(file.size)}, ${Formatters.date(file.modifiedAt)}", selected = false, selecting = false, onOpen = { onOpen(file) }, onSelect = null, longPress = true, onPreview = if (file.canPreview) ({ onPreview(file) }) else null, place = null)
    }
}

@Composable
private fun Places(state: HomeUiState?, actions: HomeActions) {
    Heading(R.string.home_places)
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = RakSpace.edge),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = if (hasLargeText()) 1 else 2,
    ) {
        val free = @Composable { space: Space -> stringResource(R.string.place_free, Formatters.size(space.free)) }
        PlaceBox(stringResource(R.string.place_internal), state?.space?.let { free(it) }.orEmpty(), R.drawable.ic_mobile) { actions.openFolder(null) }
        val volumes = state?.cards.orEmpty().map { it.volume }
        for (card in state?.cards.orEmpty()) PlaceBox(card.volume.label(volumes).text(), free(card.space), R.drawable.ic_sd_card) { actions.openFolder(card.volume.path) }
        val linked = @Composable { on: Boolean -> stringResource(if (on) R.string.service_connected else R.string.service_connect) }
        PlaceBox(stringResource(R.string.drive), linked(state?.drive == true), R.drawable.ic_cloud, actions.openDrive)
        PlaceBox(stringResource(R.string.immich), linked(state?.immich == true), R.drawable.ic_photo_library, actions.openImmich)
        val trash = state?.trashBytes ?: 0
        PlaceBox(stringResource(R.string.trash_title), if (trash == 0L) stringResource(R.string.place_trash_empty) else Formatters.size(trash), R.drawable.ic_delete, actions.openTrash)
    }
}

@Composable
private fun FlowRowScope.PlaceBox(name: String, detail: String, icon: Int, onClick: () -> Unit) {
    val colors = LocalRakColors.current
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier
            .weight(1f)
            .yields(source)
            .clip(RakShape.action)
            .background(colors.surface)
            .clickable(role = Role.Button, interactionSource = source, onClick = onClick)
            .defaultMinSize(minHeight = 72.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = colors.primary)
        Column(Modifier.weight(1f)) {
            Text(name, style = RakType.crumbHere.copy(fontSize = RakType.segment.fontSize), maxLines = 2, overflow = TextOverflow.Ellipsis)
            FadingText(detail, RakType.rowMeta.copy(fontSize = RakType.barLabel.fontSize), color = colors.inkMuted)
        }
    }
}

/** "84,2 dari 128 GB": the unit is written once when both numbers share it. */
private fun usedLabel(used: Long, total: Long): String {
    val label = Formatters.size(used)
    val unit = Formatters.size(total).substringAfter(' ')
    return if (label.endsWith(" $unit")) label.substringBefore(' ') else label
}
