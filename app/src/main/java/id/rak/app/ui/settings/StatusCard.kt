package id.rak.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.rak.app.ui.components.RakTextButton
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType

/** How a connection stands. [urgent] ones stand out and carry their way out as a full button. */
@Composable
fun StatusCard(title: String, body: String, urgent: Boolean, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    val colors = LocalRakColors.current
    val card = modifier.fillMaxWidth().padding(start = RakSpace.edge, end = RakSpace.edge, top = 16.dp).clip(RakShape.action).semantics { liveRegion = LiveRegionMode.Polite }
    if (!urgent) {
        Row(card.background(colors.selected).padding(start = 16.dp, end = if (action == null) 16.dp else 4.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = RakType.rowTitle)
                Text(body, style = RakType.rowMeta, color = colors.inkMuted)
            }
            if (action != null) RakTextButton(action, onAction)
        }
    } else {
        Column(card.background(colors.ink).padding(16.dp)) {
            Text(title, style = RakType.section, color = colors.ground)
            Text(body, Modifier.padding(top = 2.dp), style = RakType.rowMeta, color = colors.ground)
            if (action != null) Button(
                onAction, Modifier.fillMaxWidth().padding(top = 12.dp).defaultMinSize(minHeight = 48.dp), shape = RakShape.full,
                colors = ButtonDefaults.buttonColors(containerColor = colors.ground, contentColor = colors.ink),
            ) { Text(action, style = RakType.button) }
        }
    }
}
