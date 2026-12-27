package id.rak.app.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import id.rak.app.MusicSamples
import id.rak.app.R
import id.rak.app.ui.components.UiText
import id.rak.app.data.storage.Space
import id.rak.app.core.FileKind
import id.rak.app.data.storage.usageOf
import id.rak.app.data.cloud.drive.SignInTrouble
import id.rak.app.data.cloud.immich.ImmichAlbum
import id.rak.app.data.cloud.immich.ImmichLink
import id.rak.app.data.cloud.immich.ImmichTrouble
import id.rak.app.data.cloud.immich.ImmichVersion
import id.rak.app.data.cloud.immich.Shot
import id.rak.app.data.files.FileEntry
import id.rak.app.data.prefs.ImmichSettings
import id.rak.app.data.prefs.Settings
import id.rak.app.ui.components.DockTab
import id.rak.app.ui.components.PasteBar
import id.rak.app.ui.files.Crumb
import id.rak.app.ui.files.DriveNote
import id.rak.app.ui.files.FilesUiState
import id.rak.app.ui.files.FolderActions
import id.rak.app.ui.files.FolderContent
import id.rak.app.ui.files.FolderScreen
import id.rak.app.ui.home.HomeActions
import id.rak.app.ui.home.HomeContent
import id.rak.app.ui.home.HomeUiState
import id.rak.app.ui.immich.ImmichActions
import id.rak.app.ui.immich.ImmichScreen
import id.rak.app.ui.immich.ImmichTab
import id.rak.app.ui.immich.ImmichUiState
import id.rak.app.ui.immich.Month
import id.rak.app.ui.immich.ShotViewer
import id.rak.app.ui.search.DriveFinds
import id.rak.app.ui.search.DriveSearchScreen
import id.rak.app.ui.search.SearchActions
import id.rak.app.ui.settings.AlbumChoice
import id.rak.app.ui.settings.DriveLinkState
import id.rak.app.ui.settings.DriveSettingsContent
import id.rak.app.ui.settings.ImmichFix
import id.rak.app.ui.settings.ImmichSettingsActions
import id.rak.app.ui.settings.ImmichSettingsScreen
import id.rak.app.ui.settings.ImmichSettingsState
import id.rak.app.ui.settings.Services
import id.rak.app.ui.settings.SettingsContent
import java.time.Instant
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Google Drive and Immich in light, dark and at 200% text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-320dpi")
class CloudScreenshotTest(private val look: String) {
    @get:Rule val compose = createComposeRule()

    @Before fun noPictures() = MusicSamples.withoutPictures()

    private val seen = Instant.parse("2025-12-24T07:05:00Z").toEpochMilli()
    private fun inDrive(name: String, size: Long, folder: Boolean = false) = FileEntry("drive:$name", name, folder, size, seen)
    private val files = listOf(
        inDrive("Kuliah", 0, true), inDrive("Foto keluarga", 0, true), inDrive("Proposal usaha katering tahun depan.pdf", 2_400_000), inDrive("Anggaran", 0).copy(mimeType = "application/vnd.google-apps.spreadsheet"),
        inDrive("Hujan di atap.mp3", 8_100_000), inDrive("Liburan.mp4", 312_000_000),
    )
    private fun folder(content: FolderContent, note: DriveNote = DriveNote(), root: Boolean = true) = FilesUiState(
        listOf(Crumb("drive:root", "", UiText(R.string.drive))) + if (root) emptyList() else listOf(Crumb("drive:k", "Kuliah")), emptyList(), content = content, drive = note,
    )
    private val actions = FolderActions(back = {}, search = {})

    @Test fun drive() = compose.capture(look, "drive", DockTab.Home) { FolderScreen(folder(FolderContent.Ready(files)), emptyMap(), false, actions) }

    @Test fun driveOffline() = compose.capture(look, "drive_offline", DockTab.Home) {
        FolderScreen(folder(FolderContent.Ready(files), DriveNote(seenAt = seen), root = false), emptyMap(), false, actions)
    }

    @Test fun driveSignIn() = compose.capture(look, "drive_sign_in", DockTab.Home) {
        FolderScreen(folder(FolderContent.Ready(files), DriveNote(needsSignIn = true, seenAt = seen)), emptyMap(), false, actions)
    }

    @Test fun driveOutOfReach() = compose.capture(look, "drive_out_of_reach", DockTab.Home) { FolderScreen(folder(FolderContent.OutOfReach, root = false), emptyMap(), false, actions) }

    @Test fun driveEmpty() = compose.capture(look, "drive_empty", DockTab.Home) { FolderScreen(folder(FolderContent.Ready(emptyList()), root = false), emptyMap(), false, actions) }

    @Test fun drivePaste() = compose.capture(look, "drive_paste", DockTab.Home, { PasteBar("3 file", "Buka folder tujuannya", "Unggah ke sini", {}, {}) }) {
        Column { Box(Modifier.weight(1f)) { FolderScreen(folder(FolderContent.Ready(files)), emptyMap(), true, actions) } }
    }

    @Test fun driveSearch() = compose.capture(look, "drive_search", DockTab.Home) { DriveSearchScreen("li", DriveFinds.Found(files.filter { "li" in it.name.lowercase() }), emptyMap(), SearchActions()) {} }

    @Test fun driveSearchFailed() = compose.capture(look, "drive_search_failed", DockTab.Home) { DriveSearchScreen("li", DriveFinds.OutOfReach, emptyMap(), SearchActions()) {} }

    @Test fun driveRefused() = compose.capture(look, "drive_settings_refused") { DriveSettingsContent(DriveLinkState(trouble = SignInTrouble.Unknown, code = "8, 28000"), {}, {}, {}, {}) }

    @Test fun driveNotConnected() = compose.capture(look, "drive_settings_start") { DriveSettingsContent(DriveLinkState(trouble = SignInTrouble.NotSetUp), {}, {}, {}, {}) }

    @Test fun driveConnected() = compose.capture(look, "drive_settings") { DriveSettingsContent(DriveLinkState(account = "nama@contoh.com"), {}, {}, {}, {}) }

    @Test fun homeConnected() = compose.capture(look, "home_connected", DockTab.Home) {
        HomeContent(HomeUiState(Space(128_000_000_000, 43_800_000_000), drive = true, immich = true, shelf = usageOf(84_200_000_000, mapOf(FileKind.Photo to 31_400_000_000, FileKind.Video to 24_800_000_000, FileKind.Audio to 9_600_000_000))), HomeActions())
    }

    @Test fun settingsServices() = compose.capture(look, "settings_services", after = { compose.onNodeWithText("Immich").performScrollTo() }) {
        SettingsContent(Settings(), {}, {}, services = Services(drive = true, immich = false))
    }

    private val saved = ImmichSettings("http://nas.tailnet-kamu.ts.net:2283", "http://192.168.1.10:2283", hasKey = true, albumId = "a1", albumName = "Dari HP")
    private val connected = ImmichLink.Connected(viaTailscale = true, millis = 48, version = ImmichVersion(4, 0, 1))

    @Test fun immichNotConnected() = compose.capture(look, "immich_settings_start") { ImmichSettingsScreen(ImmichSettingsState(tailscaleInstalled = false), ImmichSettingsActions()) }

    @Test fun immichConnected() = compose.capture(look, "immich_settings") {
        ImmichSettingsScreen(ImmichSettingsState(saved, connected, keyEnd = "3f9a", tailscaleInstalled = true, vpn = true), ImmichSettingsActions())
    }

    @Test fun immichConnectedFurtherDown() = compose.capture(look, "immich_settings_end", after = { compose.onNodeWithText("Putuskan Immich").performScrollTo() }) {
        ImmichSettingsScreen(ImmichSettingsState(saved, connected, keyEnd = "3f9a", tailscaleInstalled = true, vpn = true), ImmichSettingsActions())
    }

    @Test fun immichWrongAddress() = compose.capture(look, "immich_settings_error") {
        ImmichSettingsScreen(ImmichSettingsState(tailscaleInstalled = true, tailscaleError = R.string.address_needs_https, keyError = R.string.key_needed), ImmichSettingsActions())
    }

    @Test fun immichGuide() = compose.capture(look, "immich_guide", window = true) { ImmichSettingsScreen(ImmichSettingsState(tailscaleInstalled = true), ImmichSettingsActions(), ImmichFix.Guide) }

    private val albums = listOf(ImmichAlbum("a1", "Dari HP", 1_204), ImmichAlbum("a2", "Keluarga", 311), ImmichAlbum("a3", "Liburan akhir tahun ke Yogyakarta dan sekitarnya", 88))

    @Test fun immichAlbumChoice() = compose.capture(look, "immich_album_choice", window = true) {
        ImmichSettingsScreen(ImmichSettingsState(saved, connected, keyEnd = "3f9a", tailscaleInstalled = true, albums = AlbumChoice.Ready(albums)), ImmichSettingsActions())
    }

    private val months = listOf(Month("2025-12-01", 7, List(7) { Shot("s$it", it % 4 == 1, seen - it * 40_000_000L, if (it % 4 == 1) 62 else null) }), Month("2025-11-01", 9), Month("2025-10-01", 8_396))
    private val library = ImmichActions(upload = {})

    @Test fun immich() = compose.capture(look, "immich", DockTab.Home) { ImmichScreen(ImmichUiState(months), connected, ImmichTab.Photos, null, library) }

    @Test fun immichAlbums() = compose.capture(look, "immich_albums", DockTab.Home) { ImmichScreen(ImmichUiState(months, albums), connected, ImmichTab.Albums, null, library) }

    @Test fun immichLoading() = compose.capture(look, "immich_loading", DockTab.Home) { ImmichScreen(ImmichUiState(), ImmichLink.Trying(wakesTailscale = true), ImmichTab.Photos, null, library) }

    @Test fun immichEmpty() = compose.capture(look, "immich_empty", DockTab.Home) { ImmichScreen(ImmichUiState(emptyList(), emptyList()), connected, ImmichTab.Photos, null, library) }

    private fun trouble(name: String, trouble: ImmichTrouble, months: List<Month>? = null) = compose.capture(look, name, DockTab.Home) {
        ImmichScreen(ImmichUiState(months, trouble = trouble), ImmichLink.Failed(trouble), ImmichTab.Photos, null, library)
    }

    @Test fun immichVpnOff() = trouble("immich_vpn_off", ImmichTrouble.VpnOff)

    @Test fun immichPermission() = trouble("immich_permission", ImmichTrouble.MissingPermission("asset.read"))

    @Test fun immichSilentLater() = trouble("immich_silent", ImmichTrouble.Silent, months)

    @Test fun viewer() = compose.capture(look, "immich_viewer") { ShotViewer(ImmichUiState(months, viewing = 0), {}, {}, {}, {}) { _, _, _ -> } }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = listOf("light", "dark", "font200")
    }
}
