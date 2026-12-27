package id.rak.app.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakType

/** The one main action of a screen or sheet. */
@Composable
fun RakButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalRakColors.current
    val source = remember { MutableInteractionSource() }
    Button(
        onClick,
        modifier.yields(source).defaultMinSize(minHeight = 56.dp),
        shape = RakShape.full,
        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp), interactionSource = source,
    ) {
        Text(label, style = RakType.button, textAlign = TextAlign.Center)
    }
}

/** The quieter alternative next to a [RakButton]. */
@Composable
fun RakTextButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick,
        modifier.defaultMinSize(minHeight = 52.dp),
        shape = RakShape.full,
        colors = ButtonDefaults.textButtonColors(contentColor = LocalRakColors.current.primary),
    ) {
        Text(label, style = RakType.button, textAlign = TextAlign.Center)
    }
}
