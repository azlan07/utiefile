package id.rak.app.ui.clean

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.data.files.FileEntry
import id.rak.app.data.storage.allCopies
import id.rak.app.data.storage.selectable
import id.rak.app.ui.components.DockSurface
import id.rak.app.ui.components.EmptyState
import id.rak.app.ui.components.FileRow
import id.rak.app.ui.components.Place
import id.rak.app.ui.components.RakButton
import id.rak.app.ui.components.RakTextButton
import id.rak.app.ui.components.canPreview
import id.rak.app.ui.components.latest
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakMotion
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType

@Immutable
class DuplicatesActions(
    val back: () -> Unit = {},
    val open: (FileEntry) -> Unit = {},
    /** Shows a picture large, after a long press on it. */
    val preview: (FileEntry) -> Unit = {},
    val delete: (Set<String>) -> Unit = {},
    /** The user reached for the last copy. */
    val lastOne: () -> Unit = {},
    val folderOf: (FileEntry) -> String = { it.path.substringBeforeLast('/').substringAfterLast('/') },
)

/** One of every group always stays: the last unselected file of a group cannot be selected (AC-09-2). */
@Composable
fun DuplicatesScreen(groups: List<List<FileEntry>>, actions: DuplicatesActions) {
    var picked by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val present = remember(groups) { groups.flatten().mapTo(HashSet()) { it.path } }
    // After a change on the disk the rule has to hold for what is left as well.
    val selected = remember(groups, picked) { picked.filter { it in present }.fold(emptySet<String>()) { all, path -> groups.selectable(all, path) } }
    BackHandler(selected.isNotEmpty()) { picked = emptyList() }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(actions.back, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back)) }
            Spacer(Modifier.weight(1f))
            if (groups.isNotEmpty()) {
                if (selected.isEmpty()) RakTextButton(stringResource(R.string.duplicates_select_all), { picked = groups.allCopies().toList() })
                else RakTextButton(stringResource(R.string.action_stop_selecting), { picked = emptyList() })
            }
        }
        val open = latest(actions.open)
        val toggle = latest<String> { path ->
            val next = groups.selectable(selected, path)
            if (next == selected) actions.lastOne() else picked = next.toList()
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("duplicates"), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "title") {
                Text(stringResource(R.string.clean_duplicates), Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 4.dp).semantics { heading() }, style = RakType.displayTitle)
                Text(stringResource(R.string.duplicates_body), Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 4.dp), style = RakType.body, color = LocalRakColors.current.inkMuted)
            }
            if (groups.isEmpty()) item(key = "empty") { EmptyState(stringResource(R.string.duplicates_none_title), stringResource(R.string.duplicates_none_body)) }
            for (group in groups) {
                item(key = "group:${group.first().path}", contentType = "group") {
                    Text(
                        stringResource(R.string.duplicates_group, Formatters.count(group.size), Formatters.size(group.first().size)),
                        Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 24.dp, bottom = 8.dp).semantics { heading() }, style = RakType.section,
                    )
                }
                itemsIndexed(group, key = { _, file -> file.path }, contentType = { _, _ -> "file" }) { index, file ->
                    val meta = stringResource(if (file == group.first()) R.string.duplicates_oldest else R.string.duplicates_copy, actions.folderOf(file), Formatters.date(file.modifiedAt))
                    FileRow(
                        file, meta, file.path in selected, selected.isNotEmpty(), onOpen = { open(file) }, onSelect = { toggle(file.path) }, stringResource(R.string.action_select),
                        Modifier.animateItem(), longPress = true, place = Place.of(index, group.size), onPreview = if (file.canPreview && selected.isEmpty()) ({ actions.preview(file) }) else null,
                    )
                }
            }
        }
        AnimatedVisibility(selected.isNotEmpty(), enter = expandVertically(RakMotion.player()), exit = shrinkVertically(RakMotion.player())) {
            DockSurface {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    val bytes = remember(groups, selected) { groups.flatten().filter { it.path in selected }.sumOf { it.size } }
                    RakButton(stringResource(R.string.duplicates_delete, Formatters.count(selected.size), Formatters.size(bytes)), { actions.delete(selected); picked = emptyList() }, Modifier.fillMaxWidth())
                }
            }
        }
    }
}
