package id.rak.app.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import id.rak.app.R
import androidx.compose.foundation.selection.selectable
import id.rak.app.playback.SleepAfter
import id.rak.app.ui.components.RakButton
import id.rak.app.ui.components.RakSheet
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakType
import kotlinx.coroutines.delay

/** [active] is the choice that is running, [remaining] tells how long it still takes. */
@Composable
fun SleepSheet(active: SleepAfter?, remaining: () -> Long?, onPick: (SleepAfter) -> Unit, onOff: () -> Unit, onDismiss: () -> Unit) {
    val colors = LocalRakColors.current
    val left by produceState(remaining(), active) {
        while (true) {
            value = remaining()
            delay(1_000)
        }
    }
    val status = when {
        active == null -> stringResource(R.string.sleep_body)
        active == SleepAfter.Song -> stringResource(R.string.sleep_after_song)
        else -> stringResource(R.string.sleep_left, ((left ?: 0) + 59_999) / 60_000)
    }
    RakSheet(stringResource(R.string.sleep_title), onDismiss, subtitle = status) {
        Column(Modifier.padding(top = 12.dp).selectableGroup()) {
            for (option in SleepAfter.entries) {
                val on = option == active
                Row(
                    Modifier.fillMaxWidth().clip(RakShape.box).selectable(on, role = Role.RadioButton) { onPick(option) }.defaultMinSize(minHeight = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        option.minutes?.let { stringResource(R.string.sleep_minutes, it) } ?: stringResource(R.string.sleep_song), Modifier.weight(1f),
                        style = RakType.rowTitle, color = if (on) colors.primary else colors.ink,
                    )
                    if (on) Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = colors.primary)
                }
            }
        }
        if (active != null) RakButton(stringResource(R.string.sleep_off), onOff, Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}
