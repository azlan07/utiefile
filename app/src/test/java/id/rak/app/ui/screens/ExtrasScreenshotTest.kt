package id.rak.app.ui.screens

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import id.rak.app.R
import id.rak.app.data.files.FileEntry
import id.rak.app.data.vault.LockedFile
import id.rak.app.data.vault.LockedMeta
import id.rak.app.data.vault.VaultState
import id.rak.app.ui.vault.VaultActions
import id.rak.app.ui.vault.VaultScreen
import id.rak.app.ui.vault.VaultUiState
import id.rak.app.data.share.ShareTraffic
import id.rak.app.playback.sound.Preset
import id.rak.app.playback.sound.SoundSettings
import id.rak.app.ui.share.ShareScreen
import id.rak.app.ui.share.ShareUiState
import id.rak.app.ui.sound.SoundScreen
import id.rak.app.ui.sound.SoundSheet
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What phase 7 added, in light, dark and at 200% text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-320dpi")
class ExtrasScreenshotTest(private val look: String) {
    @get:Rule val compose = createComposeRule()

    @Test fun sound() = compose.capture(look, "sound") { SoundScreen(SoundSettings(true, Preset.Rock.gains, even = true), {}, {}) }

    @Test fun soundOff() = compose.capture(look, "sound_off") { SoundScreen(SoundSettings(), {}, {}) }

    @Test @Config(qualifiers = "w320dp-h640dp-320dpi") fun soundNarrow() = compose.capture(look, "sound_narrow") { SoundScreen(SoundSettings(true, listOf(12, -12, 3, 0, -4)), {}, {}) }

    @Test fun soundSheet() = compose.capture(look, "sound_sheet", window = true) { SoundSheet(SoundSettings(true, Preset.Bass.gains), {}, {}) }

    private val files = listOf(FileEntry("/s/0/Film/Liburan ke Bromo.mp4", "Liburan ke Bromo.mp4", false, 812_000_000, TODAY))
    private val url = "http://192.168.1.24:8090/k7mfw2xqpr/"

    @Test fun share() = compose.capture(look, "share") { ShareScreen(ShareUiState(files, listOf(url)), {}) }

    @Test fun shareRunning() = compose.capture(look, "share_running") { ShareScreen(ShareUiState(files + files, listOf(url, "http://10.0.0.7:8090/k7mfw2xqpr/"), ShareTraffic(2, 1, 1_240_000_000)), {}) }

    @Test fun shareNoWifi() = compose.capture(look, "share_no_wifi") { ShareScreen(ShareUiState(files, emptyList()), {}) }

    @Test fun shareNoPermission() = compose.capture(look, "share_no_permission") { ShareScreen(ShareUiState(files), {}, {}) }

    private fun locked(name: String, size: Long, dir: String) = LockedFile(name, LockedMeta(name, "/s/0/$dir", size, TODAY))
    private val vault = VaultState.Open(listOf(locked("KTP dan KK.pdf", 1_840_000, "Dokumen"), locked("IMG_2041.jpg", 3_200_000, "DCIM/Camera"), locked("Catatan ulang tahun.txt", 1_200, "Download"), locked("Video kejutan.mp4", 214_000_000, "Movies")), 0, withPhone = true)
    private fun vault(name: String, state: VaultUiState, window: Boolean = false, after: () -> Unit = {}) = compose.capture(look, name, window = window, after = after) { VaultScreen(state, canUsePhone = true, VaultActions()) }

    @Test fun vaultCreate() = vault("vault_create", VaultUiState(VaultState.None, error = R.string.vault_not_same))

    @Test fun vaultLocked() = vault("vault_locked", VaultUiState(VaultState.Locked(withPhone = true)))

    @Test fun vaultLockedPassword() = vault("vault_locked_password", VaultUiState(VaultState.Locked(withPhone = false), error = R.string.vault_wrong))

    @Test fun vaultOpen() = vault("vault_open", VaultUiState(vault))

    @Test fun vaultPicked() = vault("vault_picked", VaultUiState(vault)) { compose.onNodeWithText("IMG_2041.jpg").performTouchInput { longClick() } }

    @Test fun vaultEmpty() = vault("vault_empty", VaultUiState(VaultState.Open(emptyList(), 2, withPhone = false)))

    @Test fun vaultConfirm() = vault("vault_confirm", VaultUiState(vault, pending = files), window = true)

    @Test fun vaultMenu() = vault("vault_menu", VaultUiState(vault), window = true) { compose.onNodeWithContentDescription("Lainnya").performClick() }

    @Test fun vaultRestore() = vault("vault_restore", VaultUiState(VaultState.None, backup = "/s/0/Download/a.utievault", error = R.string.vault_wrong), window = true)

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = listOf("light", "dark", "font200")
    }
}
