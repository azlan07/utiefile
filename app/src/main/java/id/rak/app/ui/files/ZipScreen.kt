package id.rak.app.ui.files

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.ZipListing
import id.rak.app.ui.components.EmptyState
import id.rak.app.ui.components.FileRow
import id.rak.app.ui.components.RakButton
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType

@Immutable
class ZipActions(val back: () -> Unit = {}, val extract: () -> Unit = {}, val openFile: (FileEntry) -> Unit = {})

/** Looks into a ZIP without extracting it. [listing] is null while it is being read. */
@Composable
fun ZipScreen(name: String, listing: ZipListing?, actions: ZipActions) {
    var folder by rememberSaveable { mutableStateOf("") }
    val up = { folder = folder.substringBeforeLast('/', "") }
    BackHandler(folder.isNotEmpty(), up)
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        IconButton({ if (folder.isEmpty()) actions.back() else up() }, Modifier.padding(start = 12.dp, top = 12.dp).size(48.dp)) {
            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
        }
        Text(
            if (folder.isEmpty()) name else folder.substringAfterLast('/'),
            Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 4.dp).semantics { heading() },
            style = RakType.displayTitle, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        when (listing) {
            null -> LoadingRows()
            ZipListing.Encrypted -> EmptyState(stringResource(R.string.zip_encrypted_title), stringResource(R.string.zip_encrypted_body))
            ZipListing.Broken -> EmptyState(stringResource(R.string.zip_broken_title), stringResource(R.string.error_broken_archive))
            is ZipListing.Ready -> {
                val summary = stringResource(R.string.zip_summary, stringResource(R.string.count_files, Formatters.count(listing.files)), Formatters.size(listing.bytes))
                Text(
                    if (folder.isEmpty()) summary else stringResource(R.string.zip_inside, name),
                    Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 4.dp, bottom = 12.dp), style = RakType.body, color = LocalRakColors.current.inkMuted,
                )
                val entries = remember(listing, folder) { listing.children(folder) }
                Box(Modifier.weight(1f)) {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(entries, key = { it.path }) { entry ->
                            val meta = if (entry.isDirectory) stringResource(R.string.count_items, Formatters.count(listing.children(entry.path).size)) else "${Formatters.size(entry.size)}, ${Formatters.date(entry.modifiedAt)}"
                            FileRow(entry, meta, selected = false, selecting = false, onOpen = { if (entry.isDirectory) folder = entry.path else actions.openFile(entry) }, onSelect = null)
                        }
                    }
                    // Above the list, or a screen reader takes the empty list for it.
                    if (entries.isEmpty()) EmptyState(stringResource(R.string.zip_empty_title), stringResource(R.string.zip_empty_body))
                }
                if (listing.files > 0) RakButton(stringResource(R.string.zip_extract_all), actions.extract, Modifier.fillMaxWidth().padding(horizontal = RakSpace.edge, vertical = 12.dp))
            }
        }
    }
}
