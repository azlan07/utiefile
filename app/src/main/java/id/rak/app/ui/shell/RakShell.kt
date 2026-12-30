package id.rak.app.ui.shell

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import id.rak.app.AppContainer
import id.rak.app.R
import id.rak.app.core.Access
import id.rak.app.core.FileKind
import id.rak.app.data.cloud.drive.DRIVE_ROOT
import id.rak.app.data.cloud.drive.driveId
import id.rak.app.data.cloud.drive.drivePath
import id.rak.app.data.cloud.drive.isInDrive
import id.rak.app.data.db.SongEntity
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.Measure
import id.rak.app.data.files.Phase
import id.rak.app.data.files.entryOf
import id.rak.app.data.files.name
import id.rak.app.data.files.textId
import id.rak.app.ui.components.ActionBar
import id.rak.app.ui.components.BarAction
import id.rak.app.ui.components.Dock
import id.rak.app.ui.components.DockTab
import id.rak.app.ui.components.MessageBar
import id.rak.app.ui.components.PasteBar
import id.rak.app.ui.components.UiText
import id.rak.app.ui.components.text
import id.rak.app.ui.files.Destination
import id.rak.app.ui.files.FileActionsState
import id.rak.app.ui.files.FileActionsViewModel
import id.rak.app.ui.files.FileGroup
import id.rak.app.ui.files.FileIntents
import id.rak.app.ui.files.FileSheet
import id.rak.app.ui.files.FileSheets
import id.rak.app.ui.files.FilesAccessScreen
import id.rak.app.ui.files.Notice
import id.rak.app.ui.files.OperationSheet
import id.rak.app.ui.files.TrashScreen
import id.rak.app.ui.files.countOf
import id.rak.app.ui.files.label
import id.rak.app.ui.files.title
import id.rak.app.ui.home.HomeActions
import id.rak.app.ui.home.HomeScreen
import id.rak.app.ui.home.HomeViewModel
import id.rak.app.ui.music.ListKind
import id.rak.app.ui.music.MusicAccessScreen
import id.rak.app.ui.music.MusicActions
import id.rak.app.ui.music.MusicScreen
import id.rak.app.ui.music.MusicTab
import id.rak.app.ui.music.MusicViewModel
import id.rak.app.ui.music.PlaylistActions
import id.rak.app.ui.music.PlaylistEditor
import id.rak.app.ui.music.PlaylistScreen
import id.rak.app.ui.music.PlaylistSheet
import id.rak.app.ui.music.PlaylistSheets
import id.rak.app.ui.music.SongGroupScreen
import id.rak.app.ui.music.SongList
import id.rak.app.ui.music.group
import id.rak.app.ui.music.libraryOf
import id.rak.app.ui.permission.AccessRequester
import id.rak.app.ui.permission.PermissionScreen
import id.rak.app.ui.permission.rememberAccessRequester
import id.rak.app.ui.preview.EntrySaver
import id.rak.app.ui.preview.PicturePreview
import id.rak.app.ui.preview.PreviewActions
import id.rak.app.ui.search.SearchFilter
import id.rak.app.ui.settings.ImmichFix
import id.rak.app.ui.settings.Services
import id.rak.app.ui.settings.SettingsScreen
import id.rak.app.ui.sound.SoundScreen
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakMotion
import java.nio.file.Paths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Decides between the first screen and the app itself. */
@Composable
fun RakRoot(state: AppUiState?, app: AppViewModel, container: AppContainer, requests: MutableStateFlow<Intent?>) {
    LifecycleResumeEffect(app) {
        app.refreshAccess()
        onPauseOrDispose { }
    }
    val requester = rememberAccessRequester(container.permissions) { audioGranted ->
        app.refreshAccess()
        if (audioGranted) app.finishOnboarding()
    }
    Box(Modifier.fillMaxSize().background(LocalRakColors.current.ground)) {
        if (state != null) {
            Crossfade(state.asksForAccess, animationSpec = RakMotion.fade(), label = "root") { asks ->
                if (asks) {
                    PermissionScreen(requester.filesBlocked || requester.audioBlocked, requester.requestFiles, requester.requestAudio)
                } else {
                    RakShell(state.access, requester, container, requests)
                }
            }
        }
    }
}

@Composable
private fun RakShell(access: Access, requester: AccessRequester, container: AppContainer, requests: MutableStateFlow<Intent?>) {
    val nav = rememberNavController()
    // Someone who chose music only should land on music, not on an empty File world.
    val start = rememberSaveable { if (access.audio && !access.files) Routes.MUSIC else Routes.HOME }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: start
    var lastTab by remember { mutableStateOf(DockTab.Home) }
    val tab = tabFor(route)?.also { lastTab = it }

    val folderName = rememberFolderNames(container)
    val actions = viewModel { FileActionsViewModel(container.operator, container.trash, container.operations, container.shrinker, folderName, usesTrash = { container.settings.settings.first().useTrash }, cloud = { container.cloud.files }) }
    val files by actions.state.collectAsStateWithLifecycle()
    val intents = FileIntents(LocalActivity.current ?: LocalContext.current)
    LaunchedEffect(access.files) { if (access.files) container.tidyUp() }

    val editor = viewModel { PlaylistEditor(container.playlists, container.music, actions::notify) }
    val editing by editor.state.collectAsStateWithLifecycle()
    val player = rememberPlayerHost(container, access, actions, editor::pickFor, openFile = { path -> nav.openPlace(path.substringBeforeLast('/'), show = path) })
    HandleRequests(requests, player)
    var previewed by rememberSaveable(stateSaver = EntrySaver) { mutableStateOf(null) }
    val opener = rememberFileOpener(nav, container, player, actions, intents, preview = { previewed = it })
    val openMade = { path: String -> actions.dropDestination(); opener.open(entryOf(Paths.get(path))) }
    val askToNotify = rememberNotificationRequest()
    val music = viewModel { MusicViewModel(container.music, container.playlists, container.settings) }
    val connected = remember { container.cloud.settings.let { settings -> combine(settings.driveAccount, settings.immich) { account, immich -> (account != null) to immich.isComplete } } }
    val linked by connected.collectAsStateWithLifecycle(false to false)
    val services = Services(linked.first, linked.second, openDrive = dropUnlessResumed { nav.navigate(Routes.DRIVE_SETTINGS) }, openImmich = dropUnlessResumed { nav.navigate(Routes.immichSettings()) }, openSound = dropUnlessResumed { nav.navigate(Routes.SOUND) })
    /** To the phone's files, to choose what goes up. */
    val uploadTo = { to: Destination ->
        actions.pickFor(to)
        if (to == Destination.Immich) nav.navigate(Routes.list(FileGroup.Photos)) { launchSingleTop = true } else nav.openTab(DockTab.Files, isCurrent = false)
    }
    val musicActions = remember(player) {
        MusicActions(
            play = { songs, start -> player.play(songs.map { it.path }, start) },
            shuffle = { songs -> player.play(songs.map { it.path }, shuffled = true) },
            openGroup = { tab, group -> nav.navigate(Routes.group(tab, group.key)) { launchSingleTop = true } },
            songMenu = { player.showMenu(it) },
            openPlaylist = { list -> nav.navigate(Routes.group(MusicTab.Playlists, list.key)) { launchSingleTop = true } },
            createPlaylist = { editor.show(PlaylistSheet.Create()) }, addToPlaylist = editor::pickFor,
            openTab = music::open, sortBy = music::sortBy, colorsOf = container.coverColors::of,
            search = { nav.navigate(Routes.search(SearchFilter.Music)) { launchSingleTop = true } },
        )
    }

    // Behind the open player nothing can be seen, so nothing there may be read out either.
    val curtain = remember { Curtain() }
    val covered = player.sheet.open || curtain.content != null || previewed != null
    val motion = remember { PageMotion() }
    Column(Modifier.fillMaxSize().arrives().then(if (covered) Modifier.clearAndSetSemantics { } else Modifier)) {
        Box(
            Modifier
                .weight(1f)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .notes(motion),
        ) {
            NavHost(
                nav, start, Modifier.fillMaxSize(),
                enterTransition = { motion.enter(this) }, exitTransition = { motion.exit(this) },
                popEnterTransition = { motion.popEnter(this) }, popExitTransition = { motion.popExit(this) },
            ) {
                composable(Routes.HOME) {
                    HomeScreen(
                        viewModel { HomeViewModel(container.storage, container.volumes, container.trash, container.usage, container.recents, container.cleaner, connected, container.sound.state, libraryOf(container.music, container.settings), container.playback.state.map { it.current?.path }.distinctUntilChanged(), container.newFiles.files) },
                        HomeActions(
                            settings = dropUnlessResumed { nav.navigate(Routes.SETTINGS) },
                            search = dropUnlessResumed { nav.navigate(Routes.search()) },
                            openKind = { kind ->
                                val group = FileGroup.of(kind)
                                when {
                                    group != null -> nav.navigate(Routes.list(group)) { launchSingleTop = true }
                                    kind == FileKind.Audio -> nav.openTab(DockTab.Music, isCurrent = false)
                                    !intents.start { Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS) } -> actions.notify(UiText(R.string.home_no_storage_settings))
                                }
                            },
                            openFolder = { path -> nav.openPlace(path) },
                            showInFolder = { file -> nav.openPlace(file.path.substringBeforeLast('/'), show = file.path) },
                            openTrash = dropUnlessResumed { nav.navigate(Routes.TRASH) },
                            openVault = dropUnlessResumed { nav.navigate(Routes.vault()) },
                            openDrive = dropUnlessResumed { nav.navigate(if (services.drive) Routes.drive() else Routes.DRIVE_SETTINGS) },
                            openImmich = dropUnlessResumed { nav.navigate(if (services.immich) Routes.IMMICH else Routes.immichSettings()) },
                            clean = dropUnlessResumed { nav.navigate(Routes.CLEAN) },
                            openSound = dropUnlessResumed { nav.navigate(Routes.SOUND) },
                            openShrink = dropUnlessResumed { nav.navigate(Routes.list(FileGroup.Shrinkable)) },
                            openSend = dropUnlessResumed { nav.navigate(Routes.list(FileGroup.Sendable)) },
                            openMusic = { nav.openTab(DockTab.Music, isCurrent = false) },
                            shuffleAll = { container.scope.launch { player.play(libraryOf(container.music, container.settings).first().map { it.path }, shuffled = true) } },
                            resume = { song -> container.scope.launch { player.resume(song, libraryOf(container.music, container.settings).first().map { it.path }) } },
                            playing = player.isPlaying, colorsOf = container.coverColors::of,
                            openFile = opener::open, preview = opener.preview,
                            grantFiles = if (access.files) null else requester.requestFiles,
                        ),
                    )
                }
                composable(Routes.FILES) {
                    if (access.files) Folder(null, null, nav, container, actions, files.selection, files.picking, opener, player) else FilesAccessScreen(requester.filesBlocked, requester.requestFiles)
                }
                composable(
                    Routes.FOLDER,
                    listOf(navArgument(Routes.PATH) { type = NavType.StringType }, navArgument(Routes.SHOW) { type = NavType.StringType; nullable = true; defaultValue = null }),
                ) { folder ->
                    val path = folder.arguments?.getString(Routes.PATH)
                    if (access.files) Folder(path, folder.arguments?.getString(Routes.SHOW), nav, container, actions, files.selection, files.picking, opener, player) else FilesAccessScreen(requester.filesBlocked, requester.requestFiles)
                }
                composable(Routes.LIST, listOf(navArgument(Routes.NAME) { type = NavType.StringType })) { list ->
                    GroupList(FileGroup.valueOf(list.arguments?.getString(Routes.NAME).orEmpty()), nav, container, actions, files.selection, files.picking, opener)
                }
                composable(Routes.SEARCH, listOf(navArgument(Routes.NAME) { type = NavType.StringType; defaultValue = SearchFilter.All.name })) { search ->
                    Search(SearchFilter.valueOf(search.arguments?.getString(Routes.NAME).orEmpty()), access, nav, container, actions, files.selection, opener, player, folderName)
                }
                composable(Routes.CLEAN) { Clean(nav, container) }
                composable(Routes.DUPLICATES) { Duplicates(nav, container, actions, opener, folderName) }
                composable(Routes.TRASH) {
                    val entries by container.trash.entries.collectAsStateWithLifecycle(null)
                    TrashScreen(entries, onBack = dropUnlessResumed { nav.popBackStack() }, actions::restore, actions::deleteForever)
                }
                composable(Routes.MUSIC) {
                    if (access.audio) {
                        val library by music.state.collectAsStateWithLifecycle()
                        val shown by music.currentTab.collectAsStateWithLifecycle()
                        MusicScreen(library, shown, player.currentPath, musicActions)
                    } else {
                        MusicAccessScreen(requester.audioBlocked, requester.requestAudio)
                    }
                }
                composable(
                    Routes.GROUP, listOf(navArgument(Routes.TAB) { type = NavType.StringType }, navArgument(Routes.KEY) { type = NavType.StringType }),
                ) { group ->
                    val library by music.state.collectAsStateWithLifecycle()
                    val kind = MusicTab.valueOf(group.arguments?.getString(Routes.TAB) ?: MusicTab.Albums.name)
                    val key = group.arguments?.getString(Routes.KEY).orEmpty()
                    if (kind == MusicTab.Playlists) library?.let { PlaylistOf(it.playlists.firstOrNull { list -> list.key == key }, nav, player, musicActions, editor) }
                    else library?.let { SongGroupScreen(it.group(kind, key), kind, player.currentPath, onBack = dropUnlessResumed { nav.popBackStack() }, musicActions) }
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(container.settings, services, onBack = dropUnlessResumed { nav.popBackStack() })
                }
                composable(Routes.SHARE) { Share(nav, container) }
                composable(Routes.VAULT, listOf(navArgument(Routes.PATH) { type = NavType.StringType; nullable = true; defaultValue = null })) { page ->
                    LockedFolder(page.arguments?.getString(Routes.PATH), nav, container, actions, intents, curtain, askToNotify)
                }
                composable(Routes.SOUND) {
                    val sound by container.sound.state.collectAsStateWithLifecycle()
                    SoundScreen(sound, container.sound::change, onBack = dropUnlessResumed { nav.popBackStack() })
                }
                composable(Routes.DRIVE_SETTINGS) { DriveSettings(nav, container, actions, intents) }
                composable(Routes.DRIVE, listOf(navArgument(Routes.ID) { type = NavType.StringType; defaultValue = DRIVE_ROOT })) { drive ->
                    DriveFolder(drive.arguments?.getString(Routes.ID) ?: DRIVE_ROOT, nav, container, actions, files.selection, picking = files.clipboard != null, player = player, intents = intents)
                }
                composable(Routes.IMMICH_SETTINGS, listOf(navArgument(Routes.FIX) { type = NavType.StringType; nullable = true; defaultValue = null })) { page ->
                    ImmichSettingsPage(page.arguments?.getString(Routes.FIX)?.let(ImmichFix::valueOf), nav, container, actions, intents)
                }
                composable(Routes.IMMICH) { ImmichLibrary(null, null, nav, container, actions, intents, curtain, askToNotify) { uploadTo(Destination.Immich) } }
                composable(
                    Routes.IMMICH_ALBUM, listOf(navArgument(Routes.ID) { type = NavType.StringType }, navArgument(Routes.NAME) { type = NavType.StringType }),
                ) { album ->
                    ImmichLibrary(album.arguments?.getString(Routes.ID), album.arguments?.getString(Routes.NAME), nav, container, actions, intents, curtain, askToNotify)
                }
                composable(Routes.DRIVE_SEARCH) { DriveSearch(nav, container, actions, files.selection, player, intents) }
            }
        }
        // Screens without tabs still need the bar with "Salin", "Hapus" and so on.
        val task = if (route == Routes.LIST) entry?.arguments?.getString(Routes.NAME)?.let(FileGroup::valueOf)?.takeIf { it.isTask } else null
        val dockShown = tab != null || task != null || route in Routes.selectable && files.selection.isNotEmpty()
        if (!covered) Messages(files, actions, dockHidden = !dockShown, openMade)
        AnimatedVisibility(dockShown, enter = expandVertically(RakMotion.player()), exit = shrinkVertically(RakMotion.player())) {
            val openFolder = when {
                tab == DockTab.Files -> entry?.arguments?.getString(Routes.PATH) ?: container.volumes.primaryPath
                route == Routes.DRIVE -> drivePath(entry?.arguments?.getString(Routes.ID) ?: DRIVE_ROOT)
                else -> null
            }
            player.Dock(
                lastTab, onTab = { motion.left(); nav.openTab(it, isCurrent = it == tab) },
                instead = if (route in Routes.selectable) fileBar(
                    files, actions, task, send = { container.sending = it; actions.clearSelection(); nav.navigate(Routes.SHARE) { launchSingleTop = true } }, leaveTask = { nav.popBackStack() }, openFolder, folderName, intents, askToNotify, openFiles = { nav.openTab(DockTab.Files, isCurrent = false) },
                    backTo = { to -> if (to is Destination.Drive) nav.returnTo(Routes.drive(to.folder)) else if (!nav.popBackStack(Routes.IMMICH, inclusive = false)) nav.navigate(Routes.IMMICH) },
                ) else null,
            )
        }
    }
    curtain.content?.invoke()
    PicturePreview(
        previewed,
        PreviewActions(
            close = { previewed = null }, open = opener::open, select = if (route in Routes.selectable) actions::toggle else null,
            shrink = { actions.show(FileSheet.Shrink(listOf(it))) },
            share = { if (!intents.start { intents.share(listOf(it)) }) actions.notify(UiText(R.string.share_failed)) },
        ),
    )
    player.Overlay()
    if (covered) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { Messages(files, actions, dockHidden = true, openMade) }
    FileSheets(
        files, actions, askToNotify, showInFolder = { path -> nav.openPlace(path.substringBeforeLast('/'), show = path) }, addToPlaylist = { files -> editor.pickForPaths(files.map { it.path }) },
        uploadTo = uploadTo,
        uploadToImmich = { entries ->
            askToNotify()
            if (services.immich) actions.uploadToImmich(entries) else { actions.hideSheet(); nav.navigate(Routes.immichSettings()) }
        },
        sendOverWifi = { entries -> container.sending = entries; nav.navigate(Routes.SHARE) { launchSingleTop = true } },
        lock = { entries -> container.locking = entries; nav.navigate(Routes.vault()) { launchSingleTop = true } },
    ) { entries -> if (entries.any { it.isInDrive }) Measure(entries.size, entries.sumOf { it.size }) else withContext(Dispatchers.IO) { container.disk.measure(entries.map { it.path }) } }
    PlaylistSheets(editing, editor)
    val operation = files.operation
    if (operation != null && !files.operationHidden) OperationSheet(operation, actions::answer, actions::cancelOperation, actions::hideOperation)
}

/** [list] is null after it was deleted. */
@Composable
private fun PlaylistOf(list: SongList?, nav: NavHostController, player: PlayerHost, music: MusicActions, editor: PlaylistEditor) {
    if (list == null) {
        LaunchedEffect(Unit) { nav.popBackStack() }
        return
    }
    val remove = { song: SongEntity -> editor.remove(list.id, song) }
    PlaylistScreen(
        list, player.currentPath, if (list.kind == ListKind.Own) music.copy(songMenu = { player.showMenu(it, remove) }) else music,
        PlaylistActions(
            back = dropUnlessResumed { nav.popBackStack() }, rename = { editor.show(PlaylistSheet.Rename(list.id, list.name)) },
            delete = { editor.show(PlaylistSheet.Delete(list.id, list.name)) }, reorder = { editor.reorder(list.id, it) }, remove = remove,
        ),
    )
}

/**
 * What the dock shows instead of the tabs while files are selected or on their way to another folder. [folder] is null
 * in lists from the whole phone: files can be picked up there, but they need a real folder to land in.
 */
@Composable
private fun fileBar(
    files: FileActionsState, actions: FileActionsViewModel, task: FileGroup?, send: (List<FileEntry>) -> Unit, leaveTask: () -> Unit, folder: String?, folderName: (String) -> String, intents: FileIntents, askToNotify: () -> Unit, openFiles: () -> Unit,
    backTo: (Destination) -> Unit,
): (@Composable () -> Unit)? {
    val selected = files.selection.values.toList()
    val clipboard = files.clipboard
    val pick = { move: Boolean -> actions.pick(move); if (folder == null) openFiles() }
    val destination = files.destination
    val more = BarAction(stringResource(R.string.action_more), R.drawable.ic_more_vert) { actions.show(FileSheet.More(selected, elsewhere = folder == null)) }
    val inDrive = selected.any { it.isInDrive }
    return when {
        task != null -> {
            {
                val sends = task == FileGroup.Sendable
                PasteBar(
                    if (selected.isEmpty()) stringResource(R.string.pick_title) else countOf(selected).text(),
                    stringResource(if (selected.isNotEmpty()) if (sends) R.string.task_send_ready else R.string.task_ready else if (sends) R.string.task_send_hint else R.string.task_shrink_hint),
                    if (selected.isEmpty()) null else stringResource(if (sends) R.string.action_send else R.string.shrink_action),
                    onConfirm = { if (sends) send(selected) else actions.show(FileSheet.Shrink(selected)) }, onCancel = { if (selected.isEmpty()) leaveTask() else actions.clearSelection() },
                )
            }
        }
        destination != null && !inDrive -> {
            {
                val name = if (destination is Destination.Drive) destination.name else stringResource(R.string.immich)
                PasteBar(
                    if (selected.isEmpty()) stringResource(if (destination == Destination.Immich) R.string.pick_pictures_title else R.string.pick_title) else countOf(selected).text(),
                    if (selected.isEmpty()) stringResource(R.string.pick_hint) else stringResource(R.string.pick_target, name),
                    if (selected.isEmpty()) null else stringResource(R.string.action_upload),
                    onConfirm = { askToNotify(); actions.sendToDestination(); backTo(destination) }, onCancel = { actions.dropDestination(); backTo(destination) },
                )
            }
        }
        inDrive -> {
            {
                ActionBar(
                    listOf(
                        BarAction(stringResource(R.string.action_download), R.drawable.ic_download) { askToNotify(); actions.download(selected) },
                        BarAction(stringResource(R.string.action_copy), R.drawable.ic_content_copy) { actions.pick(false); openFiles() },
                        BarAction(stringResource(R.string.action_delete), R.drawable.ic_delete, actions::delete),
                        more,
                    ),
                )
            }
        }
        selected.isNotEmpty() -> {
            {
                ActionBar(
                    listOf(
                        BarAction(stringResource(R.string.action_copy), R.drawable.ic_content_copy) { pick(false) },
                        BarAction(stringResource(R.string.action_move), R.drawable.ic_keyboard_tab) { pick(true) },
                        BarAction(stringResource(R.string.action_share), R.drawable.ic_share) {
                            when {
                                selected.any { it.isDirectory } -> actions.notify(UiText(R.string.share_no_folders))
                                intents.start { intents.share(selected) } -> actions.clearSelection()
                                else -> actions.notify(UiText(R.string.share_failed))
                            }
                        },
                        BarAction(stringResource(R.string.action_delete), R.drawable.ic_delete, actions::delete),
                        more,
                    ),
                )
            }
        }
        clipboard != null && folder != null -> {
            {
                val here = folder.driveId
                val (hint, confirm) = when {
                    clipboard.isInDrive -> R.string.paste_download_hint to if (here == null) R.string.paste_download else R.string.paste_to_phone
                    here != null -> R.string.paste_upload_hint to R.string.paste_upload
                    else -> R.string.paste_hint to if (clipboard.move) R.string.paste_move else R.string.paste_copy
                }
                PasteBar(
                    countOf(clipboard.entries).text(), stringResource(hint), stringResource(confirm),
                    onConfirm = { if (clipboard.isInDrive && here != null) openFiles() else { askToNotify(); actions.pasteInto(folder, folderName(folder)) } }, onCancel = actions::dropClipboard,
                )
            }
        }
        else -> null
    }
}

/** Results with "Urungkan" or "Buka", and work that was sent to the background. */
@Composable
private fun Messages(files: FileActionsState, actions: FileActionsViewModel, dockHidden: Boolean, open: (path: String) -> Unit) {
    val insets = if (dockHidden) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)) else Modifier
    val notice = files.notice
    val background = files.operation?.takeIf { files.operationHidden }
    var last by remember { mutableStateOf<Notice?>(null) }
    if (notice != null) last = notice
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(notice?.id) {
        if (notice == null) return@LaunchedEffect
        delay(accessibility?.calculateRecommendedTimeoutMillis(NOTICE_MILLIS, containsText = true, containsControls = notice.undo.isNotEmpty() || notice.made != null) ?: NOTICE_MILLIS)
        actions.dismissNotice(notice)
    }
    Column(insets) {
        AnimatedVisibility(background != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            if (background != null) MessageBar(
                background.spec.title().text(), detail = (background.phase as? Phase.Running)?.progress?.hold?.let { stringResource(it.textId) },
                onClick = actions::revealOperation, onClose = actions::cancelOperation,
                closeLabel = stringResource(R.string.action_cancel_operation),
            )
        }
        AnimatedVisibility(notice != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            last?.let { shown ->
                MessageBar(shown.text.text(), action = if (shown.undo.isNotEmpty()) stringResource(R.string.action_undo) else if (shown.made != null) stringResource(R.string.preview_open) else null, onAction = { if (shown.undo.isNotEmpty()) actions.undo(shown) else shown.made?.let { actions.dismissNotice(shown); open(it) } })
            }
        }
    }
}

private const val NOTICE_MILLIS = 6_000L

/** Asked when there is first something to report, and never again after a no. */
@Composable
internal fun rememberNotificationRequest(): () -> Unit {
    val activity = LocalActivity.current
    val dialog = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && activity != null &&
            ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            dialog.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/** Each tab keeps its own back stack and scroll position; back from any tab returns to the start tab. */
private fun NavHostController.openTab(tab: DockTab, isCurrent: Boolean) {
    if (isCurrent) {
        popBackStack(tab.route, inclusive = false)
        return
    }
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Back to where the owner was before choosing files in the File tab. */
private fun NavHostController.returnTo(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

/** From Beranda or the player straight to a folder, not to where the File tab was left. */
private fun NavHostController.openPlace(path: String?, show: String? = null) {
    // First, because it also forgets that nothing was open above Beranda.
    popBackStack(Routes.FILES, inclusive = true)
    clearBackStack(Routes.FILES)
    // Saved as when a tab is left. Otherwise Navigation later takes the folders for the state of Beranda, and its tab leads back to them.
    navigate(Routes.FILES) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
    }
    if (path != null) navigate(Routes.folder(path, show))
}

/** Back to a folder that is still open, otherwise forward to it. */
internal fun NavHostController.goTo(path: String, isRoot: Boolean) {
    val route = if (isRoot) Routes.FILES else Routes.folder(path)
    if (!popBackStack(route, inclusive = false)) navigate(route)
}
