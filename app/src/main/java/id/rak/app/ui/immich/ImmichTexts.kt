package id.rak.app.ui.immich

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import id.rak.app.R
import id.rak.app.data.cloud.immich.ImmichLink
import id.rak.app.data.cloud.immich.ImmichTrouble
import id.rak.app.ui.components.UiText
import id.rak.app.ui.components.text
import id.rak.app.ui.settings.StatusCard

/** PRD §7.5: every trouble has its own words and its own way out. */
class TroubleWords(val title: Int, val body: UiText, val action: Int)

val ImmichTrouble.words get() = when (this) {
    ImmichTrouble.NoTailscale -> TroubleWords(R.string.trouble_no_tailscale, UiText(R.string.trouble_no_tailscale_body), R.string.fix_install_tailscale)
    ImmichTrouble.VpnOff -> TroubleWords(R.string.trouble_vpn_off, UiText(R.string.trouble_vpn_off_body), R.string.fix_connect)
    ImmichTrouble.Silent -> TroubleWords(R.string.trouble_silent, UiText(R.string.trouble_silent_body), R.string.action_try_again)
    ImmichTrouble.SilentAtHome -> TroubleWords(R.string.trouble_silent, UiText(R.string.trouble_silent_home_body), R.string.action_try_again)
    ImmichTrouble.NotImmich -> TroubleWords(R.string.trouble_not_immich, UiText(R.string.trouble_not_immich_body), R.string.fix_address)
    ImmichTrouble.KeyRefused -> TroubleWords(R.string.trouble_key, UiText(R.string.trouble_key_body), R.string.fix_key)
    is ImmichTrouble.MissingPermission -> TroubleWords(R.string.trouble_permission, UiText(R.string.trouble_permission_body, name), R.string.fix_guide)
    ImmichTrouble.Offline -> TroubleWords(R.string.trouble_offline, UiText(R.string.trouble_offline_body), R.string.action_try_again)
    ImmichTrouble.OnlyAtHome -> TroubleWords(R.string.trouble_only_home, UiText(R.string.trouble_only_home_body), R.string.fix_add_tailscale)
    ImmichTrouble.HomeBlocked -> TroubleWords(R.string.trouble_home_blocked, UiText(R.string.trouble_home_blocked_body), R.string.fix_add_tailscale)
}

@Composable
fun TroubleCard(trouble: ImmichTrouble, onFix: (ImmichTrouble) -> Unit, modifier: Modifier = Modifier) {
    val words = trouble.words
    StatusCard(stringResource(words.title), words.body.text(), urgent = true, modifier, stringResource(words.action)) { onFix(trouble) }
}

/** "tersambung lewat Tailscale", to follow the number of photos. */
val ImmichLink.short: Int? get() = when (this) {
    is ImmichLink.Connected -> if (viaTailscale) R.string.link_tailscale else R.string.link_home
    is ImmichLink.Trying -> if (wakesTailscale) R.string.link_waking else R.string.link_trying
    is ImmichLink.Failed -> R.string.link_failed
    ImmichLink.Idle, ImmichLink.Unset -> null
}
