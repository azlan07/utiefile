package id.rak.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.rak.app.R
import id.rak.app.data.cloud.drive.SignInTrouble
import id.rak.app.ui.components.RakButton
import id.rak.app.ui.components.RakSheet
import id.rak.app.ui.components.RakTextButton
import id.rak.app.ui.components.UiText
import id.rak.app.ui.components.text
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType

/** Opens Google's own screen whenever [viewModel] asks for it. */
@Composable
fun GoogleScreen(viewModel: DriveLinkViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { viewModel.finish(it.data) }
    val ask = state?.ask
    LaunchedEffect(ask) {
        if (ask == null) return@LaunchedEffect
        viewModel.asked()
        launcher.launch(IntentSenderRequest.Builder(ask).build())
    }
}

@Composable
fun DriveSettingsScreen(viewModel: DriveLinkViewModel, onBack: () -> Unit, onOpen: () -> Unit, onGuide: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    GoogleScreen(viewModel)
    DriveSettingsContent(state, onBack, onOpen, viewModel::signIn, viewModel::disconnect, onGuide)
}

@Composable
internal fun DriveSettingsContent(state: DriveLinkState?, onBack: () -> Unit, onOpen: () -> Unit, onSignIn: () -> Unit, onDisconnect: () -> Unit, onGuide: () -> Unit = {}) {
    var leaving by rememberSaveable { mutableStateOf(false) }
    SettingsPage(stringResource(R.string.drive), onBack) {
        if (state == null) return@SettingsPage
        val muted = LocalRakColors.current.inkMuted
        val edge = Modifier.fillMaxWidth().padding(horizontal = RakSpace.edge)
        if (state.account == null) {
            Text(stringResource(R.string.drive_intro), edge.padding(top = 8.dp), style = RakType.body, color = muted)
            Text(stringResource(R.string.drive_intro_access), edge.padding(top = 12.dp), style = RakType.body, color = muted)
            Text(stringResource(R.string.drive_intro_setup), edge.padding(top = 12.dp), style = RakType.body, color = muted)
            state.message?.let { Text(it.text(), edge.padding(top = 20.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = RakType.rowTitle) }
            if (state.notRevoked) Text(stringResource(R.string.drive_not_revoked), edge.padding(top = 20.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = RakType.rowTitle)
            RakButton(stringResource(if (state.busy) R.string.drive_waiting else R.string.drive_sign_in), onSignIn, edge.padding(top = 24.dp))
            RakTextButton(stringResource(R.string.drive_guide), onGuide, edge.padding(top = 4.dp))
        } else {
            StatusCard(
                stringResource(if (state.needsSignIn) R.string.drive_sign_in_again else R.string.service_connected), state.account, urgent = state.needsSignIn,
                action = if (state.needsSignIn) stringResource(R.string.action_sign_in_again) else null, onAction = onSignIn,
            )
            state.message?.let { Text(it.text(), edge.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = RakType.rowTitle) }
            RakButton(stringResource(R.string.drive_open), onOpen, edge.padding(top = 24.dp))
            RakTextButton(stringResource(R.string.drive_disconnect), { leaving = true }, edge.padding(top = 4.dp))
        }
    }
    if (leaving) DisconnectSheet(R.string.drive_disconnect_title, R.string.drive_disconnect_body, onConfirm = { leaving = false; onDisconnect() }, onDismiss = { leaving = false })
}

@Composable
internal fun DisconnectSheet(title: Int, body: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) = RakSheet(stringResource(title), onDismiss) {
    Column {
        Text(stringResource(body), Modifier.padding(top = 8.dp, bottom = 24.dp), style = RakType.body, color = LocalRakColors.current.inkMuted)
        RakButton(stringResource(R.string.action_disconnect), onConfirm, Modifier.fillMaxWidth())
        RakTextButton(stringResource(R.string.action_cancel), onDismiss, Modifier.fillMaxWidth().padding(top = 4.dp))
    }
}

/** What went wrong with signing in, and what to do about it. */
internal val DriveLinkState.message: UiText? get() = when (trouble) {
    null -> null
    SignInTrouble.NoPlayServices -> UiText(R.string.drive_no_play_services)
    SignInTrouble.NotSetUp -> UiText(R.string.drive_not_set_up)
    SignInTrouble.ApiOff -> UiText(R.string.drive_api_off)
    SignInTrouble.Offline -> UiText(R.string.drive_offline)
    SignInTrouble.Cancelled -> UiText(R.string.drive_cancelled)
    SignInTrouble.Unknown -> if (code == null) UiText(R.string.drive_refused) else UiText(R.string.drive_refused_code, code)
}
