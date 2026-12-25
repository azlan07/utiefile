package id.rak.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakType
import id.rak.app.ui.theme.hasLargeText

@Immutable
class BarAction(val label: String, @param:DrawableRes val icon: Int, val onClick: () -> Unit)

/** What can be done with the selection. Takes the place of the tabs. */
@Composable
fun ActionBar(actions: List<BarAction>, modifier: Modifier = Modifier) {
    val colors = LocalRakColors.current
    FittedRow(gap = 4.dp, modifier) {
        for (action in actions) {
            Column(
                Modifier
                    .defaultMinSize(minHeight = 60.dp)
                    .clip(RakShape.barAction)
                    .background(colors.surfaceHigh)
                    .clickable(role = Role.Button, onClick = action.onClick)
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
            ) {
                Icon(painterResource(action.icon), contentDescription = null, Modifier.size(22.dp), tint = colors.ink)
                Text(action.label, style = RakType.barLabel, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Asks for a destination, or for files, while the user walks through folders. Without [confirm] there is nothing to confirm yet. */
@Composable
fun PasteBar(title: String, hint: String, confirm: String?, onConfirm: () -> Unit, onCancel: () -> Unit) = Column {
    val below = hasLargeText()
    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 60.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onCancel, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.action_cancel)) }
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(title, style = RakType.rowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(hint, style = RakType.rowMeta, color = LocalRakColors.current.inkMuted, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (confirm != null && !below) RakButton(confirm, onConfirm)
    }
    if (confirm != null && below) RakButton(confirm, onConfirm, Modifier.fillMaxWidth().padding(vertical = 8.dp))
}

/** A few words above the dock: a result with "Urungkan", or work that goes on in the background, with a [detail] when it cannot. */
@Composable
fun MessageBar(
    text: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    action: String? = null,
    onAction: () -> Unit = {},
    onClick: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    closeLabel: String = "",
) {
    val colors = LocalRakColors.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RakShape.action)
            .background(colors.ink)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .defaultMinSize(minHeight = 56.dp)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(text, color = colors.ground, style = RakType.segment, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, color = colors.ground, style = RakType.rowMeta)
        }
        if (action != null) {
            Box(
                Modifier.clip(RakShape.full).clickable(role = Role.Button, onClick = onAction).defaultMinSize(minHeight = 48.dp).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text(action, color = colors.accentOnInk, style = RakType.button) }
        }
        if (onClose != null) {
            IconButton(onClose, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_close), closeLabel, tint = colors.ground) }
        }
    }
}
