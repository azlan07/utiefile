package id.rak.app.ui.home

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.rak.app.R
import id.rak.app.core.FileKind
import id.rak.app.core.Formatters
import id.rak.app.data.storage.Space
import id.rak.app.ui.components.ShelfItem
import id.rak.app.ui.components.StorageShelf
import id.rak.app.ui.components.text
import id.rak.app.ui.files.label
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType

/** Null for places that cannot be opened yet. */
@Immutable
class HomeActions(val settings: () -> Unit = {}, val openFolder: ((path: String?) -> Unit)? = null, val openTrash: () -> Unit = {})

@Composable
fun HomeScreen(viewModel: HomeViewModel, actions: HomeActions) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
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
            Text(headline, Modifier.padding(top = 8.dp).semantics { heading() }, style = RakType.displayTitle)
            Text(detail, Modifier.padding(top = 2.dp), style = RakType.body, color = muted)
            StorageShelf(sampleShelf(), Modifier.padding(top = 14.dp))
            Text(stringResource(R.string.home_shelf_sample), Modifier.padding(top = 12.dp), style = RakType.rowMeta, color = muted)
        }
        actions.openFolder?.let { Places(state, it, actions.openTrash) }
        ComponentPreview()
    }
}

@Composable
private fun Places(state: HomeUiState?, openFolder: (String?) -> Unit, openTrash: () -> Unit) {
    Text(
        stringResource(R.string.home_places),
        Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 28.dp, bottom = 12.dp).semantics { heading() }, style = RakType.section,
    )
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = RakSpace.edge),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = if (LocalDensity.current.fontScale > 1.3f) 2 else 3,
    ) {
        val free = @Composable { space: Space -> stringResource(R.string.place_free, Formatters.size(space.free)) }
        PlaceBox(stringResource(R.string.place_internal), state?.space?.let { free(it) }.orEmpty()) { openFolder(null) }
        val volumes = state?.cards.orEmpty().map { it.volume }
        for (card in state?.cards.orEmpty()) PlaceBox(card.volume.label(volumes).text(), free(card.space)) { openFolder(card.volume.path) }
        val trash = state?.trashBytes ?: 0
        PlaceBox(stringResource(R.string.trash_title), if (trash == 0L) stringResource(R.string.place_trash_empty) else Formatters.size(trash), openTrash)
    }
}

@Composable
private fun FlowRowScope.PlaceBox(name: String, detail: String, onClick: () -> Unit) {
    val colors = LocalRakColors.current
    Column(
        Modifier
            .weight(1f)
            .clip(RakShape.box)
            .border(1.dp, colors.line, RakShape.box)
            .clickable(role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 72.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(name, style = RakType.crumbHere.copy(fontSize = RakType.segment.fontSize))
        Text(detail, style = RakType.rowMeta.copy(fontSize = RakType.barLabel.fontSize), color = colors.inkMuted)
    }
}

/** "84,2 dari 128 GB": the unit is written once when both numbers share it. */
private fun usedLabel(used: Long, total: Long): String {
    val label = Formatters.size(used)
    val unit = Formatters.size(total).substringAfter(' ')
    return if (label.endsWith(" $unit")) label.substringBefore(' ') else label
}

/** The design's example. Real numbers per kind arrive in phase 4. */
@Composable
internal fun sampleShelf() = listOf(
    ShelfItem(FileKind.Photo, stringResource(R.string.kind_photo), "31,4 GB", 314),
    ShelfItem(FileKind.Video, stringResource(R.string.kind_video), "24,8 GB", 248),
    ShelfItem(FileKind.App, stringResource(R.string.kind_app), "12,7 GB", 127),
    ShelfItem(FileKind.Audio, stringResource(R.string.kind_audio), "9,6 GB", 96),
    ShelfItem(FileKind.Other, stringResource(R.string.kind_other), "3,6 GB", 36),
    ShelfItem(FileKind.Document, stringResource(R.string.kind_document), "2,1 GB", 21),
)
