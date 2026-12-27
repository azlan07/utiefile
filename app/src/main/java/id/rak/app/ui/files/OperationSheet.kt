package id.rak.app.ui.files

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.data.cloud.drive.isInDrive
import id.rak.app.data.files.Conflict
import id.rak.app.data.files.ConflictChoice
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.Operation
import id.rak.app.data.files.OperationKind
import id.rak.app.data.files.OperationSpec
import id.rak.app.data.files.Phase
import id.rak.app.data.files.Progress
import id.rak.app.data.files.textId
import id.rak.app.ui.components.RakButton
import id.rak.app.ui.components.RakSheet
import id.rak.app.ui.components.RakTextButton
import id.rak.app.ui.components.text
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakType
import kotlinx.coroutines.delay

private const val SHOWN_FAILURES = 5

/** Progress, questions and problems of a copy or move. Quick operations are done before it would appear. */
@Composable
fun OperationSheet(operation: Operation, onAnswer: (ConflictChoice, Boolean) -> Unit, onCancel: () -> Unit, onDismiss: () -> Unit) {
    var due by remember(operation.id) { mutableStateOf(false) }
    LaunchedEffect(operation.id) { delay(400); due = true }
    val urgent = operation.phase is Phase.NeedsAnswer || operation.phase.ended
    if (!due && !urgent) return
    val title = when (val phase = operation.phase) {
        is Phase.Done -> stringResource(R.string.operation_partly_title, Formatters.count(phase.summary.failed.size))
        is Phase.Failed -> stringResource(R.string.operation_failed_title)
        else -> operation.spec.title().text()
    }
    RakSheet(title, onDismiss) { OperationContent(operation, onAnswer, onCancel, onDismiss) }
}

@Composable
internal fun ColumnScope.OperationContent(operation: Operation, onAnswer: (ConflictChoice, Boolean) -> Unit, onCancel: () -> Unit, onDismiss: () -> Unit) {
    val muted = LocalRakColors.current.inkMuted
    when (val phase = operation.phase) {
        is Phase.Failed -> {
            Text(phase.error.message().text(), Modifier.padding(top = 8.dp, bottom = 24.dp), style = RakType.body, color = muted)
            RakButton(stringResource(R.string.action_close), onDismiss, Modifier.fillMaxWidth())
        }
        is Phase.Done -> {
            val failed = phase.summary.failed
            val reason = when (operation.spec.kind) {
                OperationKind.Upload, OperationKind.Download, OperationKind.Open -> R.string.operation_partly_cloud
                OperationKind.Unlock -> R.string.operation_partly_unlock
                OperationKind.Restore -> R.string.operation_partly_restore
                OperationKind.Shrink -> R.string.operation_partly_document
                else -> R.string.operation_partly_body
            }
            Text(stringResource(reason), Modifier.padding(top = 8.dp), style = RakType.body, color = muted)
            Column(Modifier.padding(top = 8.dp, bottom = 24.dp)) {
                failed.take(SHOWN_FAILURES).forEach { name ->
                    Text(name, style = RakType.rowTitle, maxLines = 1)
                    phase.summary.reasons[name]?.let { Text(it.message().text(), Modifier.padding(bottom = 8.dp), style = RakType.rowMeta, color = muted) }
                }
                if (failed.size > SHOWN_FAILURES) Text(stringResource(R.string.operation_and_more, Formatters.count(failed.size - SHOWN_FAILURES)), style = RakType.rowMeta, color = muted)
            }
            RakButton(stringResource(R.string.action_close), onDismiss, Modifier.fillMaxWidth())
        }
        is Phase.NeedsAnswer -> {
            ProgressLines(phase.progress, secondsLeft = null, waiting = false)
            ConflictQuestion(phase.conflict, operation.spec, onAnswer)
        }
        else -> {
            val running = phase as? Phase.Running
            ProgressLines(running?.progress, running?.secondsLeft, waiting = running == null)
            RakButton(stringResource(R.string.operation_hide), onDismiss, Modifier.fillMaxWidth().padding(top = 24.dp))
            RakTextButton(stringResource(R.string.action_cancel_operation), onCancel, Modifier.fillMaxWidth().padding(top = 4.dp))
        }
    }
}

@Composable
private fun ProgressLines(progress: Progress?, secondsLeft: Int?, waiting: Boolean) {
    ProgressBars(progress?.fraction ?: 0f, Modifier.fillMaxWidth().padding(top = 16.dp))
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        val muted = LocalRakColors.current.inkMuted
        val amount = when {
            waiting -> stringResource(R.string.operation_waiting)
            progress?.hold != null -> stringResource(progress.hold.textId)
            progress == null -> stringResource(R.string.operation_preparing)
            progress.totalBytes > 0 -> amountOf(progress.bytes, progress.totalBytes)
            else -> stringResource(R.string.operation_files, Formatters.count(progress.files), Formatters.count(progress.totalFiles))
        }
        Text(amount, style = RakType.rowMeta, color = muted)
        if (secondsLeft != null) Text(timeLeft(secondsLeft), style = RakType.rowMeta, color = muted)
    }
}

/** "7,7 dari 12,4 MB": the unit is written once when both share it. */
@Composable
private fun amountOf(bytes: Long, total: Long): String {
    val done = Formatters.size(bytes)
    val all = Formatters.size(total)
    return stringResource(R.string.operation_bytes, if (done.substringAfter(' ') == all.substringAfter(' ')) done.substringBefore(' ') else done, all)
}

@Composable
private fun timeLeft(seconds: Int): String =
    if (seconds < 60) stringResource(R.string.operation_seconds_left, seconds.coerceAtLeast(1)) else stringResource(R.string.operation_minutes_left, (seconds + 30) / 60)

/** The same row of book spines as everywhere: read ones stand tall. */
@Composable
fun ProgressBars(fraction: Float, modifier: Modifier = Modifier, bars: Int = 40) {
    val colors = LocalRakColors.current
    val spoken = stringResource(R.string.operation_spoken, (fraction * 100).toInt())
    Canvas(modifier.height(28.dp).semantics { contentDescription = spoken; progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) }) {
        val gap = 3.dp.toPx()
        val width = (size.width - gap * (bars - 1)) / bars
        val done = (fraction * bars).toInt()
        for (i in 0 until bars) {
            val height = if (i < done) size.height else size.height / 2
            drawRoundRect(if (i < done) colors.primary else colors.line, Offset(i * (width + gap), size.height - height), Size(width, height), CornerRadius(1.5.dp.toPx()))
        }
    }
}

@Composable
private fun ConflictQuestion(conflict: Conflict, spec: OperationSpec, onAnswer: (ConflictChoice, Boolean) -> Unit) {
    val colors = LocalRakColors.current
    var all by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().padding(top = 20.dp).height(1.dp).background(colors.line))
    Text(stringResource(R.string.conflict_title, conflict.existing.name, folderOf(conflict, spec)), Modifier.padding(top = 20.dp), style = RakType.section)
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Side(if (spec.kind == OperationKind.Move) R.string.conflict_incoming_move else R.string.conflict_incoming, conflict.incoming, Modifier.weight(1f))
        Side(R.string.conflict_existing, conflict.existing, Modifier.weight(1f))
    }
    RakButton(stringResource(R.string.conflict_keep_both), { onAnswer(ConflictChoice.KeepBoth, all) }, Modifier.fillMaxWidth().padding(top = 20.dp))
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        RakTextButton(stringResource(R.string.conflict_replace), { onAnswer(ConflictChoice.Replace, all) }, Modifier.weight(1f))
        RakTextButton(stringResource(R.string.conflict_skip), { onAnswer(ConflictChoice.Skip, all) }, Modifier.weight(1f))
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp).clip(RakShape.box).toggleable(all, role = Role.Checkbox) { all = it }.defaultMinSize(minHeight = 48.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(if (all) R.drawable.ic_check_box else R.drawable.ic_check_box_outline_blank), contentDescription = null, tint = if (all) colors.primary else colors.inkMuted)
        Text(stringResource(R.string.conflict_all), style = RakType.segment)
    }
}

@Composable
private fun Side(label: Int, entry: FileEntry, modifier: Modifier) = Column(modifier) {
    Text(stringResource(label), style = RakType.crumbHere)
    Text("${Formatters.size(entry.size)}, ${Formatters.dateTime(entry.modifiedAt)}", style = RakType.rowMeta, color = LocalRakColors.current.inkMuted)
}

/** Deep inside a merged folder the question is about that folder, not about the one that was picked. */
private fun folderOf(conflict: Conflict, spec: OperationSpec): String {
    if (conflict.existing.isInDrive) return spec.targetName // its path says nothing about the folder
    val folder = conflict.existing.path.substringBeforeLast('/')
    return if (folder == spec.targetPath) spec.targetName else folder.substringAfterLast('/')
}
