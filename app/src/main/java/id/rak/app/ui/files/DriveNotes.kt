package id.rak.app.ui.files

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.data.cloud.drive.isGoogleDocument
import id.rak.app.data.files.FileEntry
import id.rak.app.ui.components.RakTextButton
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType

/** AC-18-3 and AC-18-5: what is shown may be old, or Google wants to see the owner. The list below stays either way. */
@Composable
internal fun DriveBanner(note: DriveNote, actions: FolderActions) {
    when {
        note.needsSignIn -> Banner(stringResource(R.string.drive_sign_in_again), stringResource(R.string.action_sign_in_again), actions.signIn)
        note.seenAt != null -> Banner(stringResource(R.string.drive_seen_at, Formatters.dateTime(note.seenAt)), stringResource(R.string.action_try_again), actions.refresh)
    }
}

@Composable
private fun Banner(text: String, action: String, onAction: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = RakSpace.edge, vertical = 8.dp).clip(RakShape.action).background(LocalRakColors.current.surfaceHigh).defaultMinSize(minHeight = 56.dp).padding(start = 16.dp, end = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(text, Modifier.weight(1f).padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = RakType.segment)
    RakTextButton(action, onAction)
}

/** Pulling down asks Drive again. On the phone there is nothing to ask: changes show by themselves. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Refreshable(note: DriveNote?, onRefresh: () -> Unit, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    if (note == null) Box(modifier, content = content) else PullToRefreshBox(note.refreshing, onRefresh, modifier.fillMaxWidth(), content = content)
}

/** "31,2 MB, 21 Des", "Google Dokumen, 21 Des". How much is in a folder is only known after opening it. */
@Composable
internal fun driveMetaOf(entry: FileEntry): String {
    val date = Formatters.date(entry.modifiedAt)
    return when {
        entry.isDirectory -> date
        isGoogleDocument(entry.mimeType.orEmpty()) -> stringResource(R.string.drive_document, date)
        else -> "${Formatters.size(entry.size)}, $date"
    }
}
