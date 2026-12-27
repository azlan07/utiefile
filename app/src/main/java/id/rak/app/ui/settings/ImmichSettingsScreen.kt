package id.rak.app.ui.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.data.cloud.immich.ImmichAlbum
import id.rak.app.data.cloud.immich.ImmichLink
import id.rak.app.data.cloud.immich.ImmichTrouble
import id.rak.app.ui.components.Block
import id.rak.app.ui.components.RakButton
import id.rak.app.ui.components.RakSheet
import id.rak.app.ui.components.RakTextButton
import id.rak.app.ui.immich.TroubleCard
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType

@Immutable
class ImmichSettingsActions(
    val back: () -> Unit = {},
    val open: () -> Unit = {},
    val save: (tailscale: String, home: String, key: String) -> Unit = { _, _, _ -> },
    val typed: () -> Unit = {},
    val test: () -> Unit = {},
    val wakeTailscale: () -> Unit = {},
    /** Its page in the app store when it is not installed. */
    val openTailscale: () -> Unit = {},
    /** Asks Android for the way to devices on the same Wi-Fi, then tests again. */
    val grantNearby: () -> Unit = {},
    val setConnectTailscale: (Boolean) -> Unit = {},
    val setWifiOnly: (Boolean) -> Unit = {},
    val chooseAlbum: () -> Unit = {},
    val closeAlbums: () -> Unit = {},
    val setAlbum: (ImmichAlbum?) -> Unit = {},
    val disconnect: () -> Unit = {},
)

/** Where on the page a trouble is dealt with. */
enum class ImmichFix { Address, Key, Guide }

/** Null for those that need no typing. */
val ImmichTrouble.fix: ImmichFix? get() = when (this) {
    ImmichTrouble.NotImmich, ImmichTrouble.OnlyAtHome, ImmichTrouble.HomeBlocked -> ImmichFix.Address
    ImmichTrouble.KeyRefused -> ImmichFix.Key
    is ImmichTrouble.MissingPermission -> ImmichFix.Guide
    else -> null
}

/** What utiefile does with the key, in the names that Immich shows where keys are made. */
private val PERMISSIONS = listOf("user.read", "asset.read", "asset.view", "asset.download", "asset.upload", "album.read", "albumAsset.create")

@Composable
fun ImmichSettingsScreen(state: ImmichSettingsState?, actions: ImmichSettingsActions, start: ImmichFix? = null) {
    var leaving by rememberSaveable { mutableStateOf(false) }
    var guide by rememberSaveable { mutableStateOf(start == ImmichFix.Guide) }
    val scroll = rememberScrollState()
    // The answer to "Simpan dan uji" stands at the top.
    LaunchedEffect(state?.savedTimes) { if ((state?.savedTimes ?: 0) > 0) scroll.animateScrollTo(0) }
    SettingsPage(stringResource(R.string.immich_settings_title), actions.back, scroll) {
        if (state == null) return@SettingsPage
        val saved = state.saved
        // What is typed belongs to what is saved: after saving or disconnecting the fields start over.
        var tailscale by rememberSaveable(state.savedTimes) { mutableStateOf(saved.tailscale.orEmpty()) }
        var home by rememberSaveable(state.savedTimes) { mutableStateOf(saved.home.orEmpty()) }
        var key by remember(state.savedTimes) { mutableStateOf("") } // never into the state that Android writes down
        var newKey by rememberSaveable(state.savedTimes) { mutableStateOf(start == ImmichFix.Key && state.savedTimes == 0) }
        val addressFocus = remember { FocusRequester() }
        val keyFocus = remember { FocusRequester() }
        var typesKey by remember { mutableStateOf(false) }
        val focus = LocalFocusManager.current

        Status(state, actions, onFix = { trouble ->
            when (trouble) {
                ImmichTrouble.NoTailscale -> actions.openTailscale()
                ImmichTrouble.VpnOff -> actions.wakeTailscale()
                ImmichTrouble.HomeBlocked -> actions.grantNearby()
                else -> when (trouble.fix) {
                    ImmichFix.Address -> addressFocus.requestFocus()
                    ImmichFix.Key -> { newKey = true; typesKey = true }
                    ImmichFix.Guide -> guide = true
                    null -> actions.test()
                }
            }
        })
        var arrived by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            if (!arrived && start == ImmichFix.Address) addressFocus.requestFocus()
            if (!arrived && start == ImmichFix.Key) typesKey = true
            arrived = true
        }
        LaunchedEffect(typesKey) { if (typesKey) keyFocus.requestFocus(); typesKey = false }

        Section(R.string.immich_server)
        Column(Modifier.padding(horizontal = RakSpace.edge)) {
            Field(R.string.immich_address_tailscale, tailscale, { tailscale = it; actions.typed() }, state.tailscaleError, R.string.immich_address_tailscale_hint, Modifier.focusRequester(addressFocus).testTag("address-tailscale"))
            Field(R.string.immich_address_home, home, { home = it; actions.typed() }, state.homeError, R.string.immich_address_home_hint, Modifier.testTag("address-home"))
            if (saved.hasKey && !newKey) KeptKey(state.keyEnd.orEmpty()) { newKey = true; typesKey = true }
            else Field(R.string.immich_key, key, { key = it; actions.typed() }, state.keyError, R.string.immich_key_hint, Modifier.focusRequester(keyFocus).testTag("api-key"), secret = true)
            RakTextButton(stringResource(R.string.immich_key_guide), { guide = true })
            if (!saved.isComplete || newKey || tailscale != saved.tailscale.orEmpty() || home != saved.home.orEmpty()) {
                RakButton(stringResource(R.string.immich_save), { focus.clearFocus(); actions.save(tailscale, home, key) }, Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }

        Section(R.string.tailscale)
        Block {
            if (state.tailscaleInstalled) LinkRow(stringResource(R.string.tailscale_open), stringResource(if (state.vpn) R.string.tailscale_on else R.string.tailscale_off), actions.openTailscale)
            else LinkRow(stringResource(R.string.fix_install_tailscale), stringResource(R.string.tailscale_missing), actions.openTailscale)
            SwitchRow(stringResource(R.string.tailscale_auto), stringResource(R.string.tailscale_auto_body), saved.connectTailscale, actions.setConnectTailscale)
        }

        Section(R.string.immich_uploads)
        Block {
            SwitchRow(stringResource(R.string.immich_wifi_only), stringResource(R.string.immich_wifi_only_body), saved.wifiOnly, actions.setWifiOnly)
            if (saved.isComplete) LinkRow(stringResource(R.string.immich_album_target), saved.albumName ?: stringResource(R.string.immich_album_none), actions.chooseAlbum)
        }
        if (saved.isComplete) {
            RakTextButton(stringResource(R.string.immich_disconnect), { leaving = true }, Modifier.fillMaxWidth().padding(start = RakSpace.edge, end = RakSpace.edge, top = 16.dp))
        }
    }
    if (guide) KeyGuide { guide = false }
    if (leaving) DisconnectSheet(R.string.immich_disconnect_title, R.string.immich_disconnect_body, onConfirm = { leaving = false; actions.disconnect() }, onDismiss = { leaving = false })
    state?.albums?.let { AlbumSheet(it, state.saved.albumId, actions) }
}

@Composable
private fun Status(state: ImmichSettingsState, actions: ImmichSettingsActions, onFix: (ImmichTrouble) -> Unit) {
    val again = stringResource(R.string.immich_test_again)
    when (val link = state.link) {
        ImmichLink.Unset -> Text(stringResource(R.string.immich_intro), Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 8.dp), style = RakType.body, color = LocalRakColors.current.inkMuted)
        ImmichLink.Idle -> if (state.saved.isComplete) StatusCard(stringResource(R.string.link_trying_title), stringResource(R.string.link_trying_body), urgent = false)
        else Text(stringResource(R.string.immich_intro), Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 8.dp), style = RakType.body, color = LocalRakColors.current.inkMuted)
        is ImmichLink.Trying -> StatusCard(
            stringResource(if (link.wakesTailscale) R.string.link_waking_title else R.string.link_trying_title), stringResource(if (link.wakesTailscale) R.string.link_waking_body else R.string.link_trying_body), urgent = false,
        )
        is ImmichLink.Connected -> {
            val version = link.version
            StatusCard(
                stringResource(if (link.viaTailscale) R.string.link_tailscale_title else R.string.link_home_title),
                if (version == null) stringResource(R.string.link_answer, link.millis) else stringResource(R.string.link_answer_version, version.toString(), link.millis),
                urgent = false, action = again, onAction = actions.test,
            )
            RakTextButton(stringResource(R.string.immich_open), actions.open, Modifier.padding(horizontal = 12.dp))
        }
        is ImmichLink.Failed -> TroubleCard(link.trouble, onFix)
    }
}

@Composable
private fun Field(label: Int, value: String, onChange: (String) -> Unit, error: Int?, hint: Int, modifier: Modifier, secret: Boolean = false) = OutlinedTextField(
    value, onChange, modifier.fillMaxWidth().padding(bottom = 12.dp),
    label = { Text(stringResource(label)) }, isError = error != null, supportingText = { Text(stringResource(error ?: hint)) },
    singleLine = true, shape = RakShape.box, textStyle = RakType.body,
    visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
    // A keyboard learns what is typed, except in a password field.
    keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else KeyboardType.Uri, autoCorrectEnabled = false, imeAction = if (secret) ImeAction.Done else ImeAction.Next),
)

@Composable
private fun KeptKey(end: String, onChange: () -> Unit) {
    val colors = LocalRakColors.current
    val spoken = if (end.isEmpty()) stringResource(R.string.immich_key_kept_short) else stringResource(R.string.immich_key_kept, end)
    Text(stringResource(R.string.immich_key), Modifier.padding(bottom = 6.dp), style = RakType.crumbHere)
    Row(Modifier.fillMaxWidth().clip(RakShape.box).border(1.dp, colors.inkMuted, RakShape.box).defaultMinSize(minHeight = 56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("••••••••$end", Modifier.weight(1f).semantics { contentDescription = spoken }, style = RakType.body)
        RakTextButton(stringResource(R.string.action_replace), onChange)
    }
}

@Composable
private fun KeyGuide(onDismiss: () -> Unit) = RakSheet(stringResource(R.string.immich_key_guide_title), onDismiss) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(stringResource(R.string.immich_key_guide_body), Modifier.padding(top = 8.dp, bottom = 12.dp), style = RakType.body, color = LocalRakColors.current.inkMuted)
        for (permission in PERMISSIONS) Text(permission, Modifier.padding(vertical = 4.dp), style = RakType.rowTitle)
        RakButton(stringResource(R.string.action_close), onDismiss, Modifier.fillMaxWidth().padding(top = 20.dp))
    }
}

@Composable
private fun AlbumSheet(choice: AlbumChoice, current: String?, actions: ImmichSettingsActions) = RakSheet(stringResource(R.string.immich_album_target), actions.closeAlbums) {
    val muted = LocalRakColors.current.inkMuted
    Column(Modifier.padding(top = 8.dp).verticalScroll(rememberScrollState())) {
        when (choice) {
            AlbumChoice.Loading -> Text(stringResource(R.string.immich_albums_loading), Modifier.padding(vertical = 16.dp), style = RakType.body, color = muted)
            AlbumChoice.Failed -> {
                Text(stringResource(R.string.immich_albums_failed), Modifier.padding(vertical = 16.dp), style = RakType.body, color = muted)
                RakButton(stringResource(R.string.action_try_again), actions.chooseAlbum, Modifier.fillMaxWidth())
            }
            is AlbumChoice.Ready -> {
                Choice(stringResource(R.string.immich_album_none), null, current == null) { actions.setAlbum(null) }
                for (album in choice.albums) Choice(album.albumName, stringResource(R.string.immich_count, Formatters.count(album.assetCount)), album.id == current) { actions.setAlbum(album) }
            }
        }
    }
}

@Composable
private fun Choice(name: String, detail: String?, active: Boolean, onClick: () -> Unit) {
    val colors = LocalRakColors.current
    Row(Modifier.fillMaxWidth().clip(RakShape.box).clickable(role = Role.RadioButton, onClick = onClick).defaultMinSize(minHeight = 56.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = RakType.rowTitle, color = if (active) colors.primary else colors.ink)
            if (detail != null) Text(detail, style = RakType.rowMeta, color = colors.inkMuted)
        }
        if (active) androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_check), contentDescription = stringResource(R.string.chosen), tint = colors.primary)
    }
}
