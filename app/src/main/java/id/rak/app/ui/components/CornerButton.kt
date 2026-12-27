package id.rak.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape

/** The one thing to add to a screen, above the dock on the right. */
@Composable
fun CornerButton(icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalRakColors.current
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.yields(source).size(60.dp).clip(RakShape.fab).background(colors.ink).clickable(role = Role.Button, interactionSource = source, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), label, tint = colors.ground) }
}
