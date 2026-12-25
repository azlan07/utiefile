package id.rak.app.ui.permission

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.ui.components.RakButton
import id.rak.app.ui.components.RakTextButton
import id.rak.app.ui.components.StorageShelf
import id.rak.app.ui.components.sampleShelf
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType

/** First screen. The buttons stay in place while the text scrolls, so they are reachable at any text size. */
@Composable
fun PermissionScreen(blocked: Boolean, onGrantFiles: () -> Unit, onMusicOnly: () -> Unit) {
    val colors = LocalRakColors.current
    Column(Modifier.fillMaxSize().background(colors.ground).safeDrawingPadding().padding(horizontal = RakSpace.edge)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 40.dp, bottom = 24.dp)) {
            StorageShelf(sampleShelf(), labels = false)
            Text(
                stringResource(R.string.permission_title),
                Modifier.padding(top = 40.dp).semantics { heading() },
                style = RakType.displayTitle,
            )
            Text(stringResource(R.string.permission_body_1), Modifier.padding(top = 16.dp), style = RakType.body, color = colors.inkMuted)
            Text(stringResource(R.string.permission_body_2), Modifier.padding(top = 12.dp), style = RakType.body, color = colors.inkMuted)
        }
        if (blocked) {
            Text(stringResource(R.string.permission_blocked), Modifier.padding(bottom = 12.dp), style = RakType.rowMeta)
        }
        RakButton(stringResource(R.string.action_grant_files), onGrantFiles, Modifier.fillMaxWidth().padding(top = 8.dp))
        RakTextButton(stringResource(R.string.action_music_only), onMusicOnly, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp))
    }
}
