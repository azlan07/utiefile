package id.rak.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import id.rak.app.R
import id.rak.app.ui.components.PlayButton
import id.rak.app.ui.components.RakButton
import id.rak.app.ui.components.RakSheet
import id.rak.app.ui.components.RakTextButton
import id.rak.app.ui.components.Waveform
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

/** Phase 1 only: lets the owner feel the player parts on a real phone. Phase 3 replaces it with the player. */
@Composable
internal fun ComponentPreview() {
    val muted = LocalRakColors.current.inkMuted
    val samples = remember { FloatArray(228) { 0.08f + 0.9f * abs(sin(it * 0.37f) * sin(it * 0.05f)) } }
    var playing by rememberSaveable { mutableStateOf(false) }
    var progress by rememberSaveable { mutableFloatStateOf(0.38f) }
    var sheet by rememberSaveable { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(playing, lifecycle) {
        if (playing) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(250)
                progress = if (progress >= 1f) 0f else progress + 0.004f
            }
        }
    }
    Column(Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 28.dp)) {
        Text(stringResource(R.string.preview_title), Modifier.semantics { heading() }, style = RakType.section)
        Text(stringResource(R.string.preview_body), Modifier.padding(top = 2.dp), style = RakType.rowMeta, color = muted)
        Waveform(
            samples, progress, Modifier.fillMaxWidth().padding(top = 16.dp),
            onSeek = { progress = it }, description = stringResource(R.string.preview_position),
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp).testTag("home-end"),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayButton(playing, onClick = { playing = !playing })
            RakTextButton(stringResource(R.string.preview_sheet), { sheet = true }, Modifier.weight(1f))
        }
    }
    if (sheet) {
        RakSheet(stringResource(R.string.preview_sheet_title), onDismiss = { sheet = false }) {
            Text(stringResource(R.string.preview_sheet_body), Modifier.padding(top = 8.dp, bottom = 24.dp), style = RakType.body, color = muted)
            RakButton(stringResource(R.string.action_close), { sheet = false }, Modifier.fillMaxWidth())
        }
    }
}
