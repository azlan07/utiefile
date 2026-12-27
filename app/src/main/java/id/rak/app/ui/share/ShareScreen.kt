package id.rak.app.ui.share

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.data.share.QrCode
import id.rak.app.data.share.ShareTraffic
import id.rak.app.ui.components.EmptyState
import id.rak.app.ui.components.SegmentRow
import id.rak.app.ui.components.comesUp
import id.rak.app.ui.components.text
import id.rak.app.ui.files.countOf
import id.rak.app.ui.settings.SettingsPage
import id.rak.app.ui.settings.StatusCard
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType

/** [grant] is null once the phone's neighbours may be reached (Android 17). */
@Composable
fun ShareScreen(state: ShareUiState, onBack: () -> Unit, grant: (() -> Unit)? = null) {
    val muted = LocalRakColors.current.inkMuted
    SettingsPage(stringResource(R.string.share_title), onBack) {
        Text(
            state.files.singleOrNull()?.name ?: countOf(state.files).text(), Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 4.dp), style = RakType.body, color = muted,
        )
        when {
            grant != null -> EmptyState(stringResource(R.string.share_permission_title), stringResource(R.string.share_permission_body), action = stringResource(R.string.share_grant), onAction = grant)
            state.failed -> EmptyState(stringResource(R.string.share_failed_title), stringResource(R.string.share_failed_body))
            state.urls == null -> Unit // for a blink
            state.urls.isEmpty() -> EmptyState(stringResource(R.string.share_no_wifi_title), stringResource(R.string.share_no_wifi_body))
            else -> Open(state.urls, state.traffic)
        }
    }
    val view = LocalView.current
    DisposableEffect(view) { // a dark screen would put Wi-Fi to sleep in the middle of a film
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
private fun Open(urls: List<String>, traffic: ShareTraffic) {
    val colors = LocalRakColors.current
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    val index = chosen.coerceAtMost(urls.lastIndex)
    val url = urls[index]
    Column(Modifier.fillMaxWidth().padding(horizontal = RakSpace.edge), horizontalAlignment = Alignment.CenterHorizontally) {
        Code(url, Modifier.comesUp().padding(top = 20.dp).widthIn(max = 300.dp).fillMaxWidth())
        SelectionContainer { Text(url.removePrefix("http://"), Modifier.padding(top = 16.dp), style = RakType.section, textAlign = TextAlign.Center) }
        if (urls.size > 1) {
            Text(stringResource(R.string.share_addresses), Modifier.padding(top = 12.dp, bottom = 8.dp), style = RakType.rowMeta, color = colors.inkMuted, textAlign = TextAlign.Center)
            SegmentRow(urls.map { it.removePrefix("http://").substringBefore(':') }, index, { chosen = it })
        }
        Text(stringResource(R.string.share_how), Modifier.fillMaxWidth().padding(top = 16.dp), style = RakType.body, color = colors.inkMuted)
    }
    StatusCard(
        when {
            traffic.active > 0 -> stringResource(R.string.share_active, Formatters.count(traffic.active))
            traffic.finished > 0 -> stringResource(R.string.share_finished, Formatters.count(traffic.finished))
            else -> stringResource(R.string.share_waiting)
        },
        if (traffic.bytes > 0) stringResource(R.string.share_sent, Formatters.size(traffic.bytes)) else stringResource(R.string.share_waiting_body), urgent = false,
    )
    Text(stringResource(R.string.share_safety), Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 16.dp), style = RakType.rowMeta, color = colors.inkMuted)
}

/** Always dark on white: many readers cannot read it the other way round. */
@Composable
private fun Code(url: String, modifier: Modifier) {
    val code = remember(url) { QrCode.of(url) } ?: return
    val spoken = stringResource(R.string.share_code)
    Box(modifier.clip(RakShape.fab).background(Color.White).padding(20.dp).semantics { contentDescription = spoken; role = Role.Image }) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
            // Whole pixels, or fine lines appear between the squares.
            val cell = (size.width / code.size).toInt().coerceAtLeast(1).toFloat()
            val start = (size.width - cell * code.size) / 2
            for (y in 0 until code.size) {
                var x = 0
                while (x < code.size) {
                    if (!code[x, y]) { x++; continue }
                    val from = x
                    while (x < code.size && code[x, y]) x++
                    drawRect(Color.Black, Offset(start + from * cell, start + y * cell), Size((x - from) * cell, cell))
                }
            }
        }
    }
}
