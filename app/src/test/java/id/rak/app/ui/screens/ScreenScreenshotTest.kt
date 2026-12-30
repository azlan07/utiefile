package id.rak.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import id.rak.app.MusicSamples
import id.rak.app.R
import id.rak.app.core.FileKind
import id.rak.app.data.db.TrashEntity
import id.rak.app.data.files.Conflict
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.FolderView
import id.rak.app.data.files.Operation
import id.rak.app.data.files.OperationKind
import id.rak.app.data.files.OperationSpec
import id.rak.app.data.files.Phase
import id.rak.app.data.files.Progress
import id.rak.app.data.files.SortBy
import id.rak.app.data.files.Summary
import id.rak.app.data.files.TransferError
import id.rak.app.data.files.sortedFor
import id.rak.app.data.prefs.Settings
import id.rak.app.data.shrink.canShrink
import id.rak.app.data.storage.JunkReport
import id.rak.app.data.storage.Scan
import id.rak.app.data.storage.Space
import id.rak.app.data.storage.Volume
import id.rak.app.data.storage.usageOf
import id.rak.app.playback.sound.Preset
import id.rak.app.playback.sound.SoundSettings
import id.rak.app.ui.clean.CleanActions
import id.rak.app.ui.clean.CleanScreen
import id.rak.app.ui.clean.CleanUiState
import id.rak.app.ui.clean.DuplicatesActions
import id.rak.app.ui.clean.DuplicatesScreen
import id.rak.app.ui.components.ActionBar
import id.rak.app.ui.components.BarAction
import id.rak.app.ui.components.DockTab
import id.rak.app.ui.components.FileIcon
import id.rak.app.ui.components.FolderIcon
import id.rak.app.ui.components.MessageBar
import id.rak.app.ui.components.PasteBar
import id.rak.app.ui.components.UiText
import id.rak.app.ui.files.Crumb
import id.rak.app.ui.files.FileGroup
import id.rak.app.ui.files.FilesAccessScreen
import id.rak.app.ui.files.FilesUiState
import id.rak.app.ui.files.FolderActions
import id.rak.app.ui.files.FolderContent
import id.rak.app.ui.files.FolderScreen
import id.rak.app.ui.files.OperationContent
import id.rak.app.ui.files.TrashScreen
import id.rak.app.ui.files.crumbsOf
import id.rak.app.ui.files.title
import id.rak.app.ui.home.Card
import id.rak.app.ui.home.HomeActions
import id.rak.app.ui.home.HomeContent
import id.rak.app.ui.home.HomeUiState
import id.rak.app.ui.home.MusicSummary
import id.rak.app.ui.music.ListKind
import id.rak.app.ui.music.MusicAccessScreen
import id.rak.app.ui.music.MusicActions
import id.rak.app.ui.music.MusicScreen
import id.rak.app.ui.music.MusicTab
import id.rak.app.ui.music.MusicUiState
import id.rak.app.ui.music.PlaylistActions
import id.rak.app.ui.music.PlaylistScreen
import id.rak.app.ui.music.SongGroupScreen
import id.rak.app.ui.music.SongList
import id.rak.app.ui.permission.PermissionScreen
import id.rak.app.ui.search.SearchActions
import id.rak.app.ui.search.SearchFilter
import id.rak.app.ui.search.SearchScreen
import id.rak.app.ui.search.SearchUiState
import id.rak.app.ui.settings.SettingsContent
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.ThemeMode
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every screen in light, dark and at 200% text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-320dpi")
class ScreenScreenshotTest(private val look: String) {
    @get:Rule val compose = createComposeRule()

    private val space = Space(total = 128_000_000_000, free = 43_800_000_000)

    /** Without this the pictures would still be loading, or not, when the screenshot is taken. */
    @Before fun noPictures() = MusicSamples.withoutPictures()

    private fun capture(name: String, tab: DockTab? = null, bar: (@Composable () -> Unit)? = null, screen: @Composable () -> Unit) =
        compose.capture(look, name, tab, bar, screen = screen)

    @Test fun permission() = capture("permission") { PermissionScreen(blocked = false, {}, {}) }

    @Test fun permissionBlocked() = capture("permission_blocked") { PermissionScreen(blocked = true, {}, {}) }

    private val shelf = usageOf(space.used, mapOf(FileKind.Photo to 31_400_000_000, FileKind.Video to 24_800_000_000, FileKind.Audio to 9_600_000_000, FileKind.Document to 40_000_000, FileKind.Other to 3_600_000_000))

    @Test fun home() = capture("home", DockTab.Home) {
        val cards = listOf(Card(Volume("/storage/1", true, ""), Space(64_000_000_000, 32_600_000_000)))
        HomeContent(
            HomeUiState(
                space, cards, 600_000_000, shelf, freeable = 6_400_000_000, recents = entries.subList(1, 5), newest = newest, volumes = listOf(internal, card), sound = SoundSettings(equalizer = true, gains = Preset.Bass.gains),
                music = MusicSummary(312, MusicSamples.library.songs.first(), MusicSamples.library.songs.first()),
            ),
            HomeActions(),
        )
    }

    private val newest get() = listOf(entries[4], entries[1], entries[7].copy(path = "/s/0/${entries[7].name}"), entries[5].copy(path = "/s/0/WhatsApp Documents/${entries[5].name}"))

    /** What is further down, and how it looks before anything was set up. */
    @Test fun homeFresh() = compose.capture(look, "home_fresh", DockTab.Home, after = { compose.onNodeWithText("Tampilkan 2 lainnya").performScrollTo() }) {
        HomeContent(HomeUiState(space, shelf = shelf, recents = entries.drop(1).take(7), newest = newest.take(2), sound = SoundSettings(), music = MusicSamples.library.songs.first().let { MusicSummary(8, null, it) }), HomeActions())
    }

    /** The squares and what is around them, also where there is no music. */
    @Test fun homeNew() = compose.capture(look, "home_new", DockTab.Home, after = { compose.onNodeWithText("Equalizer").performScrollTo() }) {
        HomeContent(HomeUiState(space, shelf = shelf, newest = newest, volumes = listOf(internal, card), sound = SoundSettings()), HomeActions())
    }

    @Test fun homeCounting() = capture("home_counting", DockTab.Home) { HomeContent(HomeUiState(space), HomeActions()) }

    @Test fun homeWithoutAccess() = capture("home_no_access", DockTab.Home) { HomeContent(HomeUiState(space), HomeActions(grantFiles = {})) }

    @Test fun homeUnreadable() = capture("home_unreadable", DockTab.Home) { HomeContent(HomeUiState(null), HomeActions()) }

    @Test fun filesWithoutAccess() = capture("files_no_access", DockTab.Files) { FilesAccessScreen(blocked = false, {}) }

    private val now = TODAY
    private val day = 24 * 60 * 60 * 1000L
    private val internal = Volume("/s/0", false, "")
    private val card = Volume("/s/1", true, "")

    private fun file(name: String, size: Long, daysAgo: Int) = FileEntry("/s/0/Download/$name", name, false, size, now - daysAgo * day)
    private val entries = listOf(
        FileEntry("/s/0/Download/Undangan", "Undangan", true, 0, now),
        file("Brosur_Rumah.pdf", 11_200_000, 0), file("Tiket_Kereta.pdf", 412_000, 0), file("Jadwal_Januari.xlsx", 780_000, 1),
        file("Foto_Pantai.jpg", 3_400_000, 400), file("Cadangan_Kontak.zip", 18_600_000, 401), file("Video_Ultah.mp4", 246_000_000, 402),
        file("Rekaman suara rapat tahunan warga komplek bagian kedua (live).mp3", 13_400_000, 403), file("rak.apk", 1_500_000, 404),
    )
    private fun folder(content: FolderContent, view: FolderView = FolderView(), path: String = "/s/0/Download") =
        FilesUiState(crumbsOf(path, listOf(internal, card)), listOf(internal, card), view, content = content)
    private val picked = entries.subList(1, 4).associateBy { it.path }
    private val folderActions = FolderActions(back = {}, childCount = { 6 })

    @Test fun files() = capture("files", DockTab.Files) { FolderScreen(folder(FolderContent.Ready(entries)), emptyMap(), false, folderActions) }

    @Test fun filesScrolled() = compose.capture(look, "files_scrolled", DockTab.Files, after = {
        compose.onNodeWithTag("files").performTouchInput { swipeUp(durationMillis = 400) }
    }) { FolderScreen(folder(FolderContent.Ready(List(30) { entries[it % entries.size].copy(path = "/s/0/Download/$it") })), emptyMap(), false, folderActions) }

    @Test fun filesRoot() = capture("files_root", DockTab.Files) {
        FolderScreen(folder(FolderContent.Ready(entries.take(1)), path = "/s/0"), emptyMap(), false, FolderActions(childCount = { 6 }))
    }

    @Test fun filesGrid() = capture("files_grid", DockTab.Files) {
        FolderScreen(folder(FolderContent.Ready(entries), FolderView(SortBy.Size, true, grid = true)), picked, false, folderActions)
    }

    /** Every sign there is, in a list and as large as in the grid. */
    @Test fun fileIcons() = compose.capture(look, "file_icons") {
        FlowRow(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val names = "a.jpg a.mp4 a.mp3 a.apk a.pdf a.docx a.xlsx a.pptx a.epub a.json a.srt a.zip a.utievault a.torrent README".split(' ')
            FolderIcon(36.dp); for (name in names) FileIcon(file(name, 1, 0), 46.dp)
            FolderIcon(62.dp); for (name in names) FileIcon(file(name, 1, 0), 76.dp)
        }
    }

    @Test fun filesEmpty() = capture("files_empty", DockTab.Files) { FolderScreen(folder(FolderContent.Ready(emptyList())), emptyMap(), false, folderActions) }

    @Test fun filesKeptByAndroid() = capture("files_android", DockTab.Files) {
        FolderScreen(folder(FolderContent.KeptByAndroid, path = "/s/0/Android/data"), emptyMap(), false, folderActions)
    }

    @Test fun filesSelected() = capture("files_selected", DockTab.Files, {
        ActionBar(
            listOf(
                BarAction("Salin", R.drawable.ic_content_copy) {}, BarAction("Pindah", R.drawable.ic_keyboard_tab) {}, BarAction("Bagikan", R.drawable.ic_share) {},
                BarAction("Hapus", R.drawable.ic_delete) {}, BarAction("Lainnya", R.drawable.ic_more_vert) {},
            ),
        )
    }) { FolderScreen(folder(FolderContent.Ready(entries)), picked, false, folderActions) }

    @Test fun filesPaste() = capture("files_paste", DockTab.Files, { PasteBar("3 file", "Buka folder tujuannya", "Salin ke sini", {}, {}) }) {
        Column {
            Box(Modifier.weight(1f)) { FolderScreen(folder(FolderContent.Ready(entries)), emptyMap(), true, folderActions) }
            MessageBar("Memindahkan 12 file ke Kartu SD", onClick = {}, onClose = {}, closeLabel = "Batalkan")
            MessageBar("Mengunggah 2 item ke Immich", detail = "Menunggu Wi-Fi", onClick = {}, onClose = {}, closeLabel = "Batalkan")
            MessageBar("3 file dipindah ke Sampah", action = "Urungkan")
        }
    }

    private fun group(group: FileGroup, files: List<FileEntry>?) = FilesUiState(
        listOf(Crumb("group", "", UiText(group.title))), emptyList(), group.view, summary = UiText(R.string.count_and_size, UiText(R.string.count_files, 1_204), "31,4 GB"),
        content = if (files == null) FolderContent.Loading else FolderContent.Ready(files.sortedFor(group.view)),
    )

    @Test fun shrinkList() = capture("shrink_list", DockTab.Home, { PasteBar("2 file", "Hasilnya disimpan di folder yang sama", "Kecilkan", {}, {}) }) {
        Column {
            val files = entries.filter { it.canShrink }.sortedByDescending { it.size }
            Box(Modifier.weight(1f)) { FolderScreen(group(FileGroup.Shrinkable, files), files.take(2).associateBy { it.path }, true, folderActions) }
            MessageBar("Hemat 7,2 MB", action = "Buka")
        }
    }

    @Test fun groupPhotos() = capture("group_photos", DockTab.Home) {
        FolderScreen(group(FileGroup.Photos, List(14) { file("IMG_20251$it.jpg", 3_000_000L + it, it) }), emptyMap(), false, folderActions)
    }

    @Test fun groupLarge() = capture("group_large", DockTab.Home) { FolderScreen(group(FileGroup.Large, entries.drop(5)), emptyMap(), false, folderActions) }

    @Test fun groupEmpty() = capture("group_empty", DockTab.Home) { FolderScreen(group(FileGroup.Installers, emptyList()), emptyMap(), false, folderActions) }

    private fun search(name: String, text: String, state: SearchUiState, filter: SearchFilter = SearchFilter.All, selection: Map<String, FileEntry> = emptyMap()) =
        capture(name) { SearchScreen(text, filter, state, selection, null, SearchActions()) }

    @Test fun searchStart() = search("search_start", "", SearchUiState())

    @Test fun searchResults() = search("search", "nada", SearchUiState("nada", MusicSamples.songs + MusicSamples.songs.map { it.copy(id = it.id + 100) }, entries.take(4)))

    @Test fun searchNothing() = search("search_none", "zzz", SearchUiState("zzz"), SearchFilter.Photos)

    private val junk = JunkReport(
        listOf(file("Video_Ultah.mp4", 3_100_000_000, 40)), listOf(file("rak.apk", 900_000_000, 40)),
        listOf(List(3) { file("Foto_Pantai${if (it == 0) "" else " ($it)"}.jpg", 900_000_000, 400 - it) }, List(2) { file("Surat${if (it == 0) "" else " salinan"}.pdf", 412_000, 30 - it) }),
    )

    @Test fun clean() = capture("clean") { CleanScreen(CleanUiState(junk, Scan.Done, 37, 600_000_000), CleanActions()) }

    @Test fun cleanScanning() = capture("clean_scanning") { CleanScreen(CleanUiState(JunkReport(), Scan.Running(10)), CleanActions()) }

    @Test fun duplicates() = capture("duplicates") {
        DuplicatesScreen(junk.duplicates!!, DuplicatesActions())
    }

    @Test fun trash() = capture("trash") {
        val rows = listOf("Brosur_Rumah.pdf" to 0, "Video_Ultah.mp4" to 12, "lama.zip" to 30).map { (name, days) ->
            TrashEntity(name, "/s/0/Download/$name", "/s/0", 200_000_000, false, now - days * day)
        }
        TrashScreen(rows, {}, {}, {}, now)
    }

    @Test fun trashEmpty() = capture("trash_empty") { TrashScreen(emptyList(), {}, {}, {}, now) }

    private val spec = OperationSpec(OperationKind.Copy, 3, "/s/0/Dokumen", "Dokumen")
    private val progress = Progress(7_700_000, 12_400_000, 1, 3, "Tiket_Kereta.pdf")

    private fun operation(name: String, phase: Phase, spec: OperationSpec = this.spec) = capture(name) {
        Column(Modifier.background(LocalRakColors.current.surface).padding(24.dp)) { OperationContent(Operation(1, spec, phase), { _, _ -> }, {}, {}) }
    }

    @Test fun operationRunning() = operation("operation_running", Phase.Running(progress, 2))

    @Test fun operationConflict() = operation(
        "operation_conflict",
        Phase.NeedsAnswer(Conflict(entries[2].copy(modifiedAt = 1_000_000_000_000), entries[2].copy(path = "/s/0/Dokumen/Tiket_Kereta.pdf", size = 398_000, modifiedAt = 1_100_000_000_000)), progress),
    )

    @Test fun operationNoSpace() = operation("operation_no_space", Phase.Failed(TransferError.NoSpace(2_300_000_000)))

    @Test fun operationDocuments() = operation(
        "operation_documents", Phase.Done(Summary(2, failed = listOf("Rekening koran.pdf", "Kontrak final.pdf"), reasons = mapOf("Rekening koran.pdf" to TransferError.LockedDocument, "Kontrak final.pdf" to TransferError.SignedDocument))),
        OperationSpec(OperationKind.Shrink, 4, "/s/0/Download", "Rekening koran.pdf"),
    )

    @Test fun operationPartly() = operation("operation_partly", Phase.Done(Summary(9, 0, List(7) { "File ke-$it.jpg" })))

    @Test fun filesWithMusic() = capture("files_music", DockTab.Files) {
        val music = listOf(FileEntry("/s/0/Musik/Demo kamar", "Demo kamar", true, 0, now)) + MusicSamples.songs.map { FileEntry(it.path, it.path.substringAfterLast('/'), false, it.sizeBytes, now) }
        FolderScreen(folder(FolderContent.Ready(music), path = "/s/0/Musik").copy(durations = MusicSamples.songs.associate { it.path to it.durationMs }), emptyMap(), false, folderActions)
    }

    @Test fun musicWithoutAccess() = capture("music_no_access", DockTab.Music) { MusicAccessScreen(blocked = false, {}) }

    private val own = SongList(ListKind.Own, MusicSamples.songs.drop(2), 1, "Perjalanan malam")
    private val library = MusicSamples.library.copy(playlists = listOf(SongList(ListKind.Liked, MusicSamples.songs.take(4)), SongList(ListKind.Played, MusicSamples.songs.drop(1)), own, SongList(ListKind.Own, emptyList(), 2, "Lari pagi")))
    private fun music(name: String, tab: MusicTab, state: MusicUiState = library) =
        capture(name, DockTab.Music) { MusicScreen(state, tab, current = MusicSamples.songs[0].path, MusicActions()) }

    @Test fun musicSongs() = music("music_songs", MusicTab.Songs)

    @Test fun musicAlbums() = music("music_albums", MusicTab.Albums)

    /** Two in a row on a narrow phone as well. */
    @Test @Config(qualifiers = "w360dp-h640dp-320dpi") fun musicAlbumsNarrow() = music("music_albums_narrow", MusicTab.Albums)

    @Test fun musicArtists() = music("music_artists", MusicTab.Artists)

    @Test fun musicFolders() = music("music_folders", MusicTab.Folders)

    @Test fun musicPlaylists() = music("music_playlists", MusicTab.Playlists)

    @Test fun playlist() = capture("playlist", DockTab.Music) { PlaylistScreen(own, MusicSamples.songs[2].path, MusicActions(), PlaylistActions()) }

    @Test fun playlistLikedEmpty() = capture("playlist_liked_empty", DockTab.Music) { PlaylistScreen(SongList(ListKind.Liked, emptyList()), null, MusicActions(), PlaylistActions()) }

    @Test fun musicEmpty() = music("music_empty", MusicTab.Songs, MusicUiState())

    @Test fun musicAlbum() = capture("music_album", DockTab.Music) { SongGroupScreen(library.albums.first { it.name == "Garam" }, MusicTab.Albums, null, {}, MusicActions()) }

    @Test fun musicFolder() = capture("music_folder", DockTab.Music) { SongGroupScreen(library.folders.first(), MusicTab.Folders, null, {}, MusicActions()) }

    @Test fun settings() = capture("settings") {
        SettingsContent(Settings(if (look == "dark") ThemeMode.Dark else ThemeMode.Light, onboarded = true), {}, {})
    }

    @Test fun settingsNotSaved() = capture("settings_not_saved") {
        SettingsContent(Settings(), {}, {}, notSaved = true)
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = listOf("light", "dark", "font200")
    }
}
