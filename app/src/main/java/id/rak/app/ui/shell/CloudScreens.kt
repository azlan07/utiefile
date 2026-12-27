package id.rak.app.ui.shell

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import id.rak.app.AppContainer
import id.rak.app.R
import id.rak.app.data.cloud.drive.DriveApi
import id.rak.app.data.cloud.drive.driveId
import id.rak.app.data.cloud.immich.ImmichLink
import id.rak.app.data.cloud.immich.ImmichTrouble
import id.rak.app.data.cloud.immich.TAILSCALE_PACKAGE
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.OperationKind
import id.rak.app.ui.components.UiText
import id.rak.app.ui.files.DriveViewModel
import id.rak.app.ui.files.FileActionsViewModel
import id.rak.app.ui.files.FileIntents
import id.rak.app.ui.files.FileSheet
import id.rak.app.ui.files.FolderActions
import id.rak.app.ui.files.FolderContent
import id.rak.app.ui.files.FolderScreen
import id.rak.app.ui.files.isSong
import id.rak.app.ui.immich.ImmichActions
import id.rak.app.ui.immich.ImmichScreen
import id.rak.app.ui.immich.ImmichTab
import id.rak.app.ui.immich.ImmichViewModel
import id.rak.app.ui.immich.ShotViewer
import id.rak.app.ui.immich.VideoStage
import id.rak.app.ui.permission.rememberNearbyRequest
import id.rak.app.ui.search.DriveFinds
import id.rak.app.ui.search.DriveSearchScreen
import id.rak.app.ui.search.DriveSearchViewModel
import id.rak.app.ui.search.SearchActions
import id.rak.app.ui.settings.DriveLinkViewModel
import id.rak.app.ui.settings.DriveSettingsScreen
import id.rak.app.ui.settings.GoogleScreen
import id.rak.app.ui.settings.ImmichFix
import id.rak.app.ui.settings.ImmichSettingsActions
import id.rak.app.ui.settings.ImmichSettingsScreen
import id.rak.app.ui.settings.ImmichSettingsViewModel
import id.rak.app.ui.settings.fix
import id.rak.app.ui.settings.message
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
private fun driveLink(container: AppContainer): DriveLinkViewModel {
    val cloud = container.cloud
    return viewModel { DriveLinkViewModel(cloud.driveAuth, cloud.settings.driveAccount, { cloud.driveApi.account() }, cloud::disconnectDrive) }
}

@Composable
internal fun DriveSettings(nav: NavHostController, container: AppContainer, actions: FileActionsViewModel, intents: FileIntents) =
    DriveSettingsScreen(
        driveLink(container), onBack = dropUnlessResumed { nav.popBackStack() }, onOpen = dropUnlessResumed { nav.navigate(Routes.drive()) { popUpTo(Routes.HOME) } },
        onGuide = { if (!intents.start { Intent(Intent.ACTION_VIEW, DRIVE_GUIDE.toUri()) }) actions.notify(UiText(R.string.drive_guide_no_browser)) },
    )

/** Opened in the browser: utiefile itself never calls GitHub. */
private const val DRIVE_GUIDE = "https://github.com/azlan07/utiefile/blob/main/docs/SETUP-DRIVE.md"

/** Opens what is tapped in Drive: folders here, songs in the player, the rest in other apps after a copy was fetched. */
private fun openInDrive(file: FileEntry, all: List<FileEntry>, nav: NavHostController, api: DriveApi, container: AppContainer, player: PlayerHost, actions: FileActionsViewModel, intents: FileIntents) {
    val id = file.path.driveId ?: return
    when {
        file.isDirectory -> nav.navigate(Routes.drive(id))
        file.isSong -> {
            val songs = all.filter { it.isSong }
            player.playStreams(songs.map { api.mediaUrl(it.path.driveId.orEmpty()) }, songs.map { it.name.substringBeforeLast('.') }, songs.indexOf(file))
        }
        else -> container.cloud.files.view(file) { copy ->
            val entry = FileEntry(copy.path, copy.name, isDirectory = false, copy.length(), copy.lastModified())
            if (!intents.start { intents.view(entry) }) actions.notify(noAppFor(entry))
        }
    }
}

@Composable
internal fun DriveFolder(folder: String, nav: NavHostController, container: AppContainer, actions: FileActionsViewModel, selection: Map<String, FileEntry>, picking: Boolean, player: PlayerHost, intents: FileIntents) {
    val cloud = container.cloud
    val viewModel = viewModel { DriveViewModel(folder, cloud.drive, container.folderViews, cloud.driveAuth.needsSignIn, cloud.networks.state) }
    val link = driveLink(container)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val linked by link.state.collectAsStateWithLifecycle()
    GoogleScreen(link)
    LaunchedEffect(linked?.trouble) { linked?.message?.let(actions::notify) }
    val content = state.content
    val entries = remember(content) { (content as? FolderContent.Ready)?.entries.orEmpty() }
    LaunchedEffect(content) { if (content is FolderContent.Ready) actions.keepOnly(content.entries) }
    val here = state.here.label?.let { cloudName() } ?: state.here.name
    val songs = remember(entries) { entries.filter { it.isSong } }
    FolderScreen(
        state, selection, picking,
        FolderActions(
            open = { openInDrive(it, entries, nav, cloud.driveApi, container, player, actions, intents) },
            goTo = { path -> path.driveId?.let { id -> if (!nav.popBackStack(Routes.drive(id), inclusive = false)) nav.navigate(Routes.drive(id)) } },
            back = dropUnlessResumed { nav.popBackStack() },
            sortBy = viewModel::sortBy, toggleGrid = viewModel::toggleGrid,
            create = { actions.show(FileSheet.Create(state.here.path, here)) },
            toggle = actions::toggle, select = actions::select, clearSelection = actions::clearSelection,
            playFolder = { shuffled -> player.playStreams(songs.map { cloud.driveApi.mediaUrl(it.path.driveId.orEmpty()) }, songs.map { it.name.substringBeforeLast('.') }, 0, shuffled) },
            search = dropUnlessResumed { nav.navigate(Routes.DRIVE_SEARCH) },
            refresh = viewModel::refresh, signIn = link::signIn,
        ),
    )
}

@Composable
private fun cloudName() = androidx.compose.ui.res.stringResource(R.string.drive)

@Composable
internal fun DriveSearch(nav: NavHostController, container: AppContainer, actions: FileActionsViewModel, selection: Map<String, FileEntry>, player: PlayerHost, intents: FileIntents) {
    val viewModel = viewModel { DriveSearchViewModel(container.cloud.drive) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val text by viewModel.text.collectAsStateWithLifecycle()
    val found = (state as? DriveFinds.Found)?.files
    LaunchedEffect(found) { if (found != null) actions.keepOnly(found) }
    DriveSearchScreen(
        text, state, selection,
        SearchActions(
            back = dropUnlessResumed { nav.popBackStack() }, type = viewModel::type,
            open = { openInDrive(it, listOf(it), nav, container.cloud.driveApi, container, player, actions, intents) },
            toggle = actions::toggle, select = actions::select, clearSelection = actions::clearSelection,
        ),
        onAgain = viewModel::again,
    )
}

/** What covers the whole app with its dock, for as long as a screen below asks for it. */
@Stable
internal class Curtain {
    var content by mutableStateOf<(@Composable () -> Unit)?>(null)
}

@Composable
internal fun ImmichLibrary(
    album: String?, name: String?, nav: NavHostController, container: AppContainer, actions: FileActionsViewModel, intents: FileIntents, curtain: Curtain, askToNotify: () -> Unit, upload: (() -> Unit)? = null,
) {
    val cloud = container.cloud
    val viewModel = viewModel {
        val uploading = container.operations.operations.map { all -> all.any { it.spec.kind == OperationKind.Upload && !it.phase.ended } }
        ImmichViewModel(cloud.immichApi, cloud.immichLink.link, album, uploading)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val link by cloud.immichLink.link.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(ImmichTab.Photos) }
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(cloud) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { cloud.immichLink.stayConnected() } }
    // Disconnected in the settings behind this screen: there is nothing left to show.
    LaunchedEffect(link) { if (link == ImmichLink.Unset && !cloud.settings.immich.first().isComplete) nav.popBackStack(Routes.IMMICH, inclusive = true) }
    val settings = dropUnlessResumed { nav.navigate(Routes.immichSettings()) }
    ImmichScreen(
        state, link, tab, name,
        ImmichActions(
            back = dropUnlessResumed { nav.popBackStack() }, settings = settings, openTab = { tab = it },
            openAlbum = { nav.navigate(Routes.immichAlbum(it.id, it.albumName)) { launchSingleTop = true } },
            view = viewModel::view, show = viewModel::show, refresh = viewModel::refresh, upload = upload,
            fix = { trouble ->
                when (trouble) {
                    ImmichTrouble.NoTailscale -> actions.openTailscale(intents, installed = false)
                    ImmichTrouble.VpnOff -> scope.launch { cloud.immichLink.connect(wake = true) }
                    ImmichTrouble.Silent, ImmichTrouble.SilentAtHome, ImmichTrouble.Offline -> { scope.launch { cloud.immichLink.connect(again = true) }; viewModel.refresh() }
                    else -> nav.navigate(Routes.immichSettings(trouble.fix)) { launchSingleTop = true }
                }
            },
        ),
    )
    if (state.viewing != null) DisposableEffect(Unit) {
        curtain.content = {
            val shown by viewModel.state.collectAsStateWithLifecycle()
            ShotViewer(
                shown, onPlace = viewModel::view, onNeed = viewModel::show, onClose = { viewModel.view(null) }, onDownload = { askToNotify(); scope.launch { cloud.files.downloadFromImmich(listOf(it)) } },
            ) { shot, bars, onTap -> VideoStage(shot, bars, onTap, cloud.http.client) }
        }
        onDispose { curtain.content = null }
    }
}

/** Its page in the app store as long as it is not there. */
private fun FileActionsViewModel.openTailscale(intents: FileIntents, installed: Boolean) {
    val opened = if (installed) intents.start { intents.launch(TAILSCALE_PACKAGE) }
    else intents.start { Intent(Intent.ACTION_VIEW, "market://details?id=$TAILSCALE_PACKAGE".toUri()) } || intents.start { Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$TAILSCALE_PACKAGE".toUri()) }
    if (!opened) notify(UiText(R.string.tailscale_not_opened))
}

@Composable
internal fun ImmichSettingsPage(start: ImmichFix?, nav: NavHostController, container: AppContainer, actions: FileActionsViewModel, intents: FileIntents) {
    val cloud = container.cloud
    val viewModel = viewModel { ImmichSettingsViewModel(cloud.settings, cloud.immichLink, cloud.immichApi, cloud.outside.tailscale, cloud.networks.state, cloud::disconnectImmich) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.lookAgain()
        onPauseOrDispose { }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.stayConnected() } }
    val nearby = rememberNearbyRequest(container.permissions) { viewModel.test() }
    ImmichSettingsScreen(
        state,
        ImmichSettingsActions(
            back = dropUnlessResumed { nav.popBackStack() },
            open = dropUnlessResumed { if (!nav.popBackStack(Routes.IMMICH, inclusive = false)) nav.navigate(Routes.IMMICH) { popUpTo(Routes.HOME) } },
            save = viewModel::save, typed = viewModel::typed, test = { viewModel.test() }, wakeTailscale = { viewModel.test(wake = true) },
            openTailscale = { actions.openTailscale(intents, state?.tailscaleInstalled == true) }, grantNearby = { nearby?.invoke() ?: viewModel.test() }, setConnectTailscale = viewModel::setConnectTailscale, setWifiOnly = viewModel::setWifiOnly,
            chooseAlbum = viewModel::chooseAlbum, closeAlbums = viewModel::closeAlbums, setAlbum = viewModel::setAlbum, disconnect = viewModel::disconnect,
        ),
        start,
    )
}
