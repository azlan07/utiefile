package id.rak.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakMotion
import id.rak.app.ui.theme.RakType

/** One choice out of a few. */
@Composable
fun SegmentRow(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    FittedRow(gap = 4.dp, modifier.selectableGroup()) {
        options.forEachIndexed { index, label ->
            Segment(label, index == selected) {
                if (index != selected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onSelect(index)
            }
        }
    }
}

@Composable
private fun Segment(label: String, active: Boolean, onClick: () -> Unit) {
    val colors = LocalRakColors.current
    val radius by animateDpAsState(if (active) 24.dp else 10.dp, RakMotion.select(), label = "segmentRadius")
    val container by animateColorAsState(if (active) colors.ink else colors.surfaceHigh, RakMotion.fade(), label = "segmentFill")
    val content by animateColorAsState(if (active) colors.ground else colors.ink, RakMotion.fade(), label = "segmentText")
    Box(
        Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(radius.coerceAtLeast(0.dp)))
            .background(container)
            .selectable(active, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = content, style = RakType.segment, maxLines = 1, softWrap = false)
    }
}
