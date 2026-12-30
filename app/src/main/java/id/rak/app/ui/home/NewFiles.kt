package id.rak.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.data.files.FileEntry
import id.rak.app.data.storage.Volume
import id.rak.app.ui.components.FileFace
import id.rak.app.ui.components.canPreview
import id.rak.app.ui.components.text
import id.rak.app.ui.components.yields
import id.rak.app.ui.files.label
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType
import id.rak.app.ui.theme.hasLargeText

private const val SQUARES = 4

/** Round like the square at the top, and hardly at the bottom, where the letters are. */
private val Pressed = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp)

/** What came to the phone last, as squares. Each leads to the folder it lies in. Empty squares while [files] is null. */
@Composable
internal fun NewFiles(files: List<FileEntry>?, volumes: List<Volume>, actions: HomeActions) {
    val inRow = if (hasLargeText()) 2 else SQUARES
    Column(Modifier.padding(horizontal = RakSpace.edge), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (row in (files ?: List(SQUARES) { null }).chunked(inRow)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (file in row) {
                if (file == null) Waiting(Modifier.weight(1f)) else NewFile(file, folderOf(file, volumes), actions, Modifier.weight(1f))
            }
            repeat(inRow - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun NewFile(file: FileEntry, folder: String, actions: HomeActions, modifier: Modifier) {
    val source = remember { MutableInteractionSource() }
    Column(
        modifier.yields(source).clip(Pressed).combinedClickable(
            role = Role.Button, interactionSource = source, onClickLabel = stringResource(R.string.home_new_open), onClick = { actions.showInFolder(file) },
            onLongClickLabel = stringResource(R.string.action_preview), onLongClick = if (file.canPreview) ({ actions.preview(file) }) else null,
        ),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RakShape.action).background(LocalRakColors.current.surface)) {
            FileFace(file, if (hasLargeText()) 96.dp else 52.dp, Modifier.matchParentSize(), RakShape.action, covers = true)
        }
        Text(file.name, Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp), style = RakType.barLabel, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        Text(folder, Modifier.padding(start = 2.dp, end = 2.dp, bottom = 2.dp), style = RakType.newFileMeta, color = LocalRakColors.current.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** As high as the real one. */
@Composable
private fun Waiting(modifier: Modifier) = Column(modifier) {
    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RakShape.action).background(LocalRakColors.current.surfaceHigh))
    Text("", Modifier.padding(top = 6.dp), style = RakType.barLabel)
    Text("", Modifier.padding(bottom = 2.dp), style = RakType.newFileMeta)
}

@Composable
private fun folderOf(file: FileEntry, volumes: List<Volume>): String {
    val folder = file.path.substringBeforeLast('/')
    val volume = volumes.firstOrNull { it.path == folder } ?: return folder.substringAfterLast('/')
    return if (volume.removable) volume.label(volumes).text() else stringResource(R.string.place_internal) // the short name: there is little room
}
