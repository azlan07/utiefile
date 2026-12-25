package id.rak.app.ui.files

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.data.db.TrashEntity
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.TRASH_DAYS
import id.rak.app.data.files.location
import id.rak.app.data.files.name
import id.rak.app.ui.components.ActionBar
import id.rak.app.ui.components.BarAction
import id.rak.app.ui.components.DockSurface
import id.rak.app.ui.components.EmptyState
import id.rak.app.ui.components.FileRow
import id.rak.app.ui.components.RakButton
import id.rak.app.ui.components.RakSheet
import id.rak.app.ui.components.RakTextButton
import id.rak.app.ui.components.text
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakMotion
import id.rak.app.ui.theme.RakType

private const val DAY_MILLIS = 24L * 60 * 60 * 1000

/** Whole days until a file goes for good. */
internal fun daysLeft(deletedAt: Long, now: Long): Int = (TRASH_DAYS - (now - deletedAt) / DAY_MILLIS).toInt().coerceAtLeast(0)

/** [entries] is null until the database has answered. */
@Composable
fun TrashScreen(
    entries: List<TrashEntity>?,
    onBack: () -> Unit,
    onRestore: (List<String>) -> Unit,
    onDeleteForever: (List<String>) -> Unit,
    now: Long = remember { System.currentTimeMillis() },
) {
    var picked by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var deleting by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val all = entries.orEmpty()
    val files = remember(all) { all.associate { it.id to it.asFile() } }
    val selection = picked.filter { it in files }
    val clear = { picked = emptyList() }
    BackHandler(selection.isNotEmpty(), clear)

    Column(Modifier.fillMaxSize()) {
        if (selection.isEmpty()) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back)) }
                Spacer(Modifier.weight(1f))
                if (all.isNotEmpty()) RakTextButton(stringResource(R.string.trash_empty_action), { deleting = all.map { it.id } })
            }
            Text(stringResource(R.string.trash_title), Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp).semantics { heading() }, style = RakType.displayTitle)
            if (all.isNotEmpty()) {
                Text(
                    stringResource(R.string.trash_summary, countOf(files.values).text(), Formatters.size(all.sumOf { it.sizeBytes })),
                    Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 12.dp), style = RakType.body, color = LocalRakColors.current.inkMuted,
                )
            }
        } else {
            SelectionHeader(selection.map(files::getValue), onClear = clear, onAll = { picked = all.map { it.id } })
        }
        Box(Modifier.weight(1f)) {
            if (entries != null && entries.isEmpty()) EmptyState(stringResource(R.string.trash_empty_title), stringResource(R.string.trash_empty_body))
            LazyColumn(Modifier.fillMaxSize()) {
                items(all, key = { it.id }) { entry ->
                    val toggle = { picked = if (entry.id in picked) picked - entry.id else picked + entry.id }
                    val left = daysLeft(entry.deletedAt, now)
                    val size = Formatters.size(entry.sizeBytes)
                    val meta = if (left == 0) stringResource(R.string.trash_today, size) else stringResource(R.string.trash_days_left, size, left)
                    FileRow(files.getValue(entry.id), meta, entry.id in picked, selecting = true, toggle, toggle, stringResource(R.string.action_select), Modifier.animateItem())
                }
            }
        }
        AnimatedVisibility(selection.isNotEmpty(), enter = expandVertically(RakMotion.player()), exit = shrinkVertically(RakMotion.player())) {
            DockSurface {
                ActionBar(
                    listOf(
                        BarAction(stringResource(R.string.trash_restore), R.drawable.ic_restore_from_trash) { onRestore(selection); clear() },
                        BarAction(stringResource(R.string.trash_delete_forever), R.drawable.ic_delete_forever) { deleting = selection },
                    ),
                )
            }
        }
    }
    val doomed = deleting.mapNotNull(files::get)
    if (doomed.isNotEmpty()) {
        RakSheet(stringResource(R.string.trash_confirm_title, countOf(doomed).text()), onDismiss = { deleting = emptyList() }) {
            Text(stringResource(R.string.trash_confirm_body), Modifier.padding(top = 8.dp, bottom = 24.dp), style = RakType.body, color = LocalRakColors.current.inkMuted)
            RakButton(stringResource(R.string.trash_delete_forever), { onDeleteForever(deleting); deleting = emptyList(); clear() }, Modifier.fillMaxWidth())
            RakTextButton(stringResource(R.string.action_cancel), { deleting = emptyList() }, Modifier.fillMaxWidth().padding(top = 4.dp))
        }
    }
}

private fun TrashEntity.asFile() = FileEntry(location().toString(), name, isDirectory, sizeBytes, deletedAt)
