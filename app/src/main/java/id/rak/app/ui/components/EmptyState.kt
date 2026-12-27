package id.rak.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakType

/** Says what is missing and, when there is a way forward, offers exactly one action. */
@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier.comesUp().fillMaxWidth().padding(horizontal = 40.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, Modifier.semantics { heading() }, style = RakType.sheetTitle, textAlign = TextAlign.Center)
        Text(
            body,
            Modifier.padding(top = 8.dp),
            style = RakType.body,
            color = LocalRakColors.current.inkMuted,
            textAlign = TextAlign.Center,
        )
        if (action != null) RakButton(action, onAction, Modifier.padding(top = 24.dp))
    }
}
