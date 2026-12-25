package id.rak.app.ui.clean

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.core.FileKind
import id.rak.app.core.Formatters
import id.rak.app.data.storage.JunkReport
import id.rak.app.data.storage.Scan
import id.rak.app.ui.components.RakTextButton
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType
import id.rak.app.ui.theme.hasLargeText

/** [report] is null until the files are known. */
@Immutable
data class CleanUiState(val report: JunkReport? = null, val scan: Scan = Scan.Idle, val trashFiles: Int = 0, val trashBytes: Long = 0) {
    val freeable get() = (report?.freeable ?: 0) + trashBytes
}

@Immutable
class CleanActions(
    val back: () -> Unit = {}, val openLarge: () -> Unit = {}, val openDuplicates: () -> Unit = {}, val openInstallers: () -> Unit = {}, val openTrash: () -> Unit = {},
    val startScan: () -> Unit = {}, val stopScan: () -> Unit = {},
)

/** Suggests, never decides: every row leads to a list where nothing is selected yet. */
@Composable
fun CleanScreen(state: CleanUiState, actions: CleanActions) {
    val muted = LocalRakColors.current.inkMuted
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(top = 12.dp, bottom = 24.dp)) {
        IconButton(actions.back, Modifier.padding(start = 12.dp).size(48.dp)) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back)) }
        Text(
            when {
                state.report == null -> stringResource(R.string.info_counting)
                state.freeable > 0 -> stringResource(R.string.clean_title, Formatters.size(state.freeable))
                state.scan is Scan.Running -> stringResource(R.string.clean_checking)
                state.report.duplicates == null -> stringResource(R.string.home_clean_unknown)
                else -> stringResource(R.string.clean_nothing)
            },
            Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 4.dp).semantics { heading() }, style = RakType.displayTitle,
        )
        Text(stringResource(R.string.clean_body), Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 8.dp, bottom = 16.dp), style = RakType.body, color = muted)

        val large = state.report?.large.orEmpty()
        val installers = state.report?.installers.orEmpty()
        val copies = state.report?.duplicates?.flatMap { it.drop(1) }
        val sizes = listOf(large.sumOf { it.size }, copies.orEmpty().sumOf { it.size }, installers.sumOf { it.size }, state.trashBytes)
        val most = sizes.max()
        val counting = stringResource(R.string.info_counting)
        val nothing = stringResource(R.string.clean_group_empty)

        Group(R.string.clean_large, if (state.report == null) counting else if (large.isEmpty()) nothing else stringResource(R.string.clean_large_detail, Formatters.count(large.size)), sizes[0], most, FileKind.Video, actions.openLarge.takeIf { large.isNotEmpty() })
        val scanning = state.scan is Scan.Running
        Group(
            R.string.clean_duplicates,
            when {
                scanning -> stringResource(R.string.clean_scanning)
                copies == null -> stringResource(R.string.clean_not_scanned)
                copies.isEmpty() -> nothing
                else -> stringResource(R.string.clean_duplicates_detail, Formatters.count(copies.size))
            },
            sizes[1], most, FileKind.Photo, if (scanning) null else if (copies == null) actions.startScan else actions.openDuplicates.takeIf { copies.isNotEmpty() },
        )
        if (scanning) RakTextButton(stringResource(R.string.clean_stop), actions.stopScan, Modifier.padding(start = 100.dp))
        Group(R.string.clean_installers, if (state.report == null) counting else if (installers.isEmpty()) nothing else stringResource(R.string.clean_installers_detail, Formatters.count(installers.size)), sizes[2], most, FileKind.App, actions.openInstallers.takeIf { installers.isNotEmpty() })
        Group(R.string.trash_title, if (state.trashFiles == 0) nothing else stringResource(R.string.clean_trash_detail, Formatters.count(state.trashFiles)), sizes[3], most, FileKind.Other, actions.openTrash.takeIf { state.trashFiles > 0 })
    }
}

/** A book lying on its own piece of shelf, as thick as what could be freed. */
@Composable
private fun Group(name: Int, detail: String, bytes: Long, most: Long, colour: FileKind, onClick: (() -> Unit)?) {
    val colors = LocalRakColors.current
    val below = hasLargeText()
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.semantics(mergeDescendants = true) { })
            .defaultMinSize(minHeight = 104.dp)
            .padding(horizontal = RakSpace.edge, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(72.dp), contentAlignment = Alignment.BottomCenter) {
            if (bytes > 0) Box(Modifier.padding(bottom = 4.dp).fillMaxWidth().height((8 + 56 * bytes.toDouble() / most).dp).clip(RakShape.spine).background(colors.spines.getValue(colour).fill))
            Box(Modifier.fillMaxWidth().height(4.dp).background(colors.ink))
        }
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(stringResource(name), style = RakType.section)
            Text(detail, style = RakType.rowMeta, color = colors.inkMuted)
            if (bytes > 0 && below) Text(Formatters.size(bytes), style = RakType.section.copy(fontFeatureSettings = "tnum"))
        }
        if (bytes > 0 && !below) Text(Formatters.size(bytes), style = RakType.section.copy(fontFeatureSettings = "tnum"))
    }
}
