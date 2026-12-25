package id.rak.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType

/** Bottom sheet for operations and choices. Closes on back, on a swipe down, and on a tap outside. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RakSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    /** For lists whose rows reach the edges. They bring their own padding, and the sheet gets a close button. */
    closeLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalRakColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
        shape = RakShape.sheet,
        containerColor = colors.surface,
        contentColor = colors.ink,
        tonalElevation = 0.dp,
        scrimColor = Color(0xFF081417).copy(alpha = 0.56f),
        dragHandle = null,
    ) {
        val edge = if (closeLabel == null) RakSpace.edge else 0.dp
        Column(Modifier.fillMaxWidth().padding(start = edge, end = edge, top = if (closeLabel == null) 28.dp else 20.dp, bottom = if (closeLabel == null) 24.dp else 0.dp)) {
            if (closeLabel == null) {
                Heading(title, subtitle)
            } else {
                Row(Modifier.padding(start = RakSpace.edge, end = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Heading(title, subtitle) }
                    IconButton(onDismiss, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_close), closeLabel) }
                }
            }
            content()
        }
    }
}

@Composable
private fun Heading(title: String, subtitle: String?) {
    Text(title, Modifier.semantics { heading() }, style = RakType.sheetTitle)
    if (subtitle != null) Text(subtitle, style = RakType.rowMeta, color = LocalRakColors.current.inkMuted)
}
