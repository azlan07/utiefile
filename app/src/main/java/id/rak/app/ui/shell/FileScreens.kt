package id.rak.app.ui.shell

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import id.rak.app.AppContainer
import id.rak.app.R
import id.rak.app.core.Access
import id.rak.app.data.files.Catalog
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.RecentFiles
import id.rak.app.data.files.ZipListing
import id.rak.app.data.files.name
import id.rak.app.data.pdf.openPdf
import id.rak.app.data.pdf.pdfPasswordsWork
import id.rak.app.data.share.SharePage
import id.rak.app.data.storage.Cleaner
import id.rak.app.data.storage.Scan
import id.rak.app.data.vault.BACKUP_SUFFIX
import id.rak.app.data.vault.VaultState
import id.rak.app.ui.clean.CleanActions
import id.rak.app.ui.clean.CleanScreen
import id.rak.app.ui.clean.CleanUiState
import id.rak.app.ui.clean.DuplicatesActions
import id.rak.app.ui.clean.DuplicatesScreen
import id.rak.app.ui.components.UiText
import id.rak.app.ui.files.FileActionsViewModel
import id.rak.app.ui.files.FileGroup
import id.rak.app.ui.files.FileGroupViewModel
import id.rak.app.ui.files.FileIntents
import id.rak.app.ui.files.FileSheet
import id.rak.app.ui.files.FilesViewModel
import id.rak.app.ui.files.FolderActions
import id.rak.app.ui.files.FolderContent
import id.rak.app.ui.files.FolderScreen
import id.rak.app.ui.files.ZipActions
import id.rak.app.ui.files.ZipScreen
import id.rak.app.ui.files.crumbsOf
import id.rak.app.ui.files.isSong
import id.rak.app.ui.files.label
import id.rak.app.ui.pdf.PdfActions
import id.rak.app.ui.pdf.PdfScreen
import id.rak.app.ui.pdf.PdfViewModel
import id.rak.app.ui.permission.rememberNearbyRequest
import id.rak.app.ui.search.SearchActions
import id.rak.app.ui.search.SearchFilter
import id.rak.app.ui.search.SearchScreen
import id.rak.app.ui.search.SearchViewModel
import id.rak.app.ui.share.ShareScreen
import id.rak.app.ui.share.ShareViewModel
import id.rak.app.ui.vault.VaultActions
import id.rak.app.ui.vault.VaultScreen
import id.rak.app.ui.vault.VaultViewModel
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** Opens anything that can be tapped in a list of files: folders, ZIPs and PDFs inside utiefile, songs in the player, the rest in other apps. */
@Stable
internal class FileOpener(
    private val nav: NavHostController, private val lifecycle: Lifecycle, private val scope: CoroutineScope, private val recents: RecentFiles,
    private val player: PlayerHost, private val actions: FileActionsViewModel, private val intents: FileIntents,
    /** Shows a picture over everything. */
    val preview: (FileEntry) -> Unit,
) {
    /** [songs] become the queue when [file] is one of them. While files are picked for an upload, a tap picks. */
    fun open(file: FileEntry, songs: List<String> = listOf(file.path)) {
        if (!file.isDirectory && actions.state.value.destination != null) return actions.toggle(file)
        if (file.isDirectory || file.extension in OWN_PAGES || file.name.endsWith(BACKUP_SUFFIX, ignoreCase = true)) {
            // A second tap during the transition would open it twice. Not launchSingleTop: that would replace this folder, because all folders share one destination.
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
            nav.navigate(
                when {
                    file.isDirectory -> Routes.folder(file.path)
                    file.extension == "zip" -> Routes.zip(file.path)
                    file.extension == "pdf" -> Routes.pdf(file.path)
                    else -> Routes.vault(file.path)
                },
            )
        } else if (file.isSong) {
            player.play(songs, songs.indexOf(file.path).coerceAtLeast(0), open = true)
        } else if (!intents.start { intents.view(file) }) {
            actions.notify(noAppFor(file))
            return
        }
        if (!file.isDirectory) scope.launch { recents.opened(file.path) }
    }
}

/** What utiefile shows itself. */
private val OWN_PAGES = setOf("zip", "pdf")

internal fun noAppFor(file: FileEntry) = if (file.extension.isEmpty()) UiText(R.string.open_no_app_unknown) else UiText(R.string.open_no_app, file.extension.uppercase())

@Composable
internal fun rememberFileOpener(nav: NavHostController, container: AppContainer, player: PlayerHost, actions: FileActionsViewModel, intents: FileIntents, preview: (FileEntry) -> Unit): FileOpener {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return remember(nav, lifecycle, player) { FileOpener(nav, lifecycle, container.scope, container.recents, player, actions, intents, preview) }
}

/** What a folder is called on screen: a storage root has no name of its own. */
@Composable
internal fun rememberFolderNames(container: AppContainer): (String) -> String {
    val resources = LocalResources.current
    return remember(resources) {
        { path -> crumbsOf(path, container.volumes.all()).last().let { crumb -> crumb.label?.let { resources.getString(it.id, *it.args.toTypedArray()) } ?: crumb.name } }
    }
}

/** [path] is null for the start of the File tab. [show] is a file to point out. */
@Composable
internal fun Folder(
    path: String?, show: String?, nav: NavHostController, container: AppContainer, actions: FileActionsViewModel, selection: Map<String, FileEntry>, picking: Boolean,
    opener: FileOpener, player: PlayerHost,
) {
    val viewModel = viewModel {
        val folder = path ?: container.volumes.primaryPath
        FilesViewModel(folder, container.files, container.folderViews, container.settings, container.volumes, container.music.durationsIn(folder))
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val content = state.content
    LaunchedEffect(content) { if (content is FolderContent.Ready) actions.keepOnly(content.entries) }
    val back = dropUnlessResumed { nav.popBackStack() }
    val songs = remember(content) { (content as? FolderContent.Ready)?.entries.orEmpty().filter { it.isSong }.map { it.path } }
    FolderScreen(
        state, selection, picking,
        FolderActions(
            open = { file -> opener.open(file, songs) },
            goTo = { target -> nav.goTo(target, isRoot = target == container.volumes.primaryPath) },
            back = if (path == null) null else back,
            sortBy = viewModel::sortBy, toggleGrid = viewModel::toggleGrid, toggleHidden = viewModel::toggleHidden,
            create = { actions.show(FileSheet.Create(viewModel.path)) },
            openTrash = dropUnlessResumed { nav.navigate(Routes.TRASH) },
            toggle = actions::toggle, select = actions::select, clearSelection = actions::clearSelection, childCount = viewModel::childCount,
            playFolder = { shuffled -> player.play(songs, shuffled = shuffled, open = true) },
            search = dropUnlessResumed { nav.navigate(Routes.search()) }, preview = opener.preview,
        ),
        show,
    )
}

@Composable
internal fun GroupList(group: FileGroup, nav: NavHostController, container: AppContainer, actions: FileActionsViewModel, selection: Map<String, FileEntry>, picking: Boolean, opener: FileOpener) {
    val viewModel = viewModel { FileGroupViewModel(group, container.catalog.state, container.cleaner.report, container.folderViews, container.settings) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val content = state.content
    LaunchedEffect(content) { if (content is FolderContent.Ready) actions.keepOnly(content.entries) }
    FolderScreen(
        state, selection, picking,
        FolderActions(
            open = { opener.open(it) }, back = dropUnlessResumed { nav.popBackStack() },
            sortBy = viewModel::sortBy, toggleGrid = viewModel::toggleGrid, toggleHidden = viewModel::toggleHidden,
            openTrash = dropUnlessResumed { nav.navigate(Routes.TRASH) },
            toggle = actions::toggle, select = actions::select, clearSelection = actions::clearSelection, preview = opener.preview,
        ),
    )
}

@Composable
internal fun Search(
    start: SearchFilter, access: Access, nav: NavHostController, container: AppContainer, actions: FileActionsViewModel, selection: Map<String, FileEntry>, opener: FileOpener,
    player: PlayerHost, folderName: (String) -> String,
) {
    // Without access the lists stay empty, but they must not look unfinished.
    val viewModel = viewModel { SearchViewModel(if (access.files) container.catalog.state else flowOf(Catalog(emptyList())), container.music.songs, container.settings, start) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val text by viewModel.text.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    LaunchedEffect(state.files) { if (!state.searching) actions.keepOnly(state.files) }
    SearchScreen(
        text, filter, state, selection, player.currentPath,
        SearchActions(
            back = dropUnlessResumed { nav.popBackStack() }, type = viewModel::type, filterBy = viewModel::filterBy,
            play = { songs, index -> player.play(songs.map { it.path }, index) }, songMenu = { player.showMenu(it) }, open = { opener.open(it) },
            toggle = actions::toggle, select = actions::select, clearSelection = actions::clearSelection, folderOf = { folderName(it.path.substringBeforeLast('/')) },
            preview = opener.preview,
        ),
    )
}

@Composable
internal fun Zip(path: String, nav: NavHostController, container: AppContainer, actions: FileActionsViewModel, askToNotify: () -> Unit) {
    val listing by produceState<ZipListing?>(null, path) { value = container.zips.list(path) }
    val back = dropUnlessResumed { nav.popBackStack() }
    ZipScreen(
        path.substringAfterLast('/'), listing,
        ZipActions(back, extract = { askToNotify(); actions.extract(path); back() }, openFile = { actions.notify(UiText(R.string.zip_extract_first)) }),
    )
}

/** The page that hands files to other devices. After Android closed utiefile there is nothing left to hand out. */
@Composable
internal fun Share(nav: NavHostController, container: AppContainer) {
    val texts = LocalResources.current
    val viewModel = viewModel { ShareViewModel(container.sending, container.addresses, SharePage(texts)::of) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val grant = rememberNearbyRequest(container.permissions)
    val activity = LocalActivity.current
    LaunchedEffect(Unit) { if (state.files.isEmpty()) nav.popBackStack() }
    LifecycleStartEffect(viewModel, grant == null) {
        if (grant == null) viewModel.start()
        onStopOrDispose { if (activity?.isChangingConfigurations != true) viewModel.stop() }
    }
    ShareScreen(state, onBack = dropUnlessResumed { nav.popBackStack() }, grant)
}

/** The search for duplicates starts by itself the first time. Leaving for one of the lists lets it go on, leaving altogether stops it. */
private class CleanVisit(private val cleaner: Cleaner) : ViewModel() {
    init { if (cleaner.scan.value == Scan.Idle) cleaner.start() }

    override fun onCleared() = cleaner.stop()
}

@Composable
internal fun Clean(nav: NavHostController, container: AppContainer) {
    val report by container.cleaner.report.collectAsStateWithLifecycle(null)
    val scan by container.cleaner.scan.collectAsStateWithLifecycle()
    val trash by container.trash.entries.collectAsStateWithLifecycle(emptyList())
    viewModel { CleanVisit(container.cleaner) }
    fun to(route: String): () -> Unit = { nav.navigate(route) { launchSingleTop = true } }
    CleanScreen(
        CleanUiState(report, scan, trash.size, trash.sumOf { it.sizeBytes }),
        CleanActions(
            back = dropUnlessResumed { nav.popBackStack() }, openLarge = to(Routes.list(FileGroup.Large)), openInstallers = to(Routes.list(FileGroup.Installers)),
            openDuplicates = to(Routes.DUPLICATES), openTrash = to(Routes.TRASH), startScan = container.cleaner::start, stopScan = container.cleaner::stop,
        ),
    )
}

@Composable
internal fun Duplicates(nav: NavHostController, container: AppContainer, actions: FileActionsViewModel, opener: FileOpener, folderName: (String) -> String) {
    val report by container.cleaner.report.collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    val groups = report?.duplicates ?: return
    DuplicatesScreen(
        groups,
        DuplicatesActions(
            back = dropUnlessResumed { nav.popBackStack() }, open = { opener.open(it) }, preview = opener.preview,
            delete = { selected -> scope.launch { actions.delete(container.cleaner.confirmed(selected)) } },
            lastOne = { actions.notify(UiText(R.string.duplicates_last)) }, folderOf = { folderName(it.path.substringBeforeLast('/')) },
        ),
    )
}

/** The vault. [backup] is a file to restore from. */
@Composable
internal fun LockedFolder(backup: String?, nav: NavHostController, container: AppContainer, actions: FileActionsViewModel, intents: FileIntents, curtain: Curtain, askToNotify: () -> Unit) {
    val device = container.deviceLock
    val viewModel = viewModel {
        val chosen = container.locking
        container.locking = emptyList()
        VaultViewModel(container.vault, container.operations, chosen, backup, { "${container.volumes.primaryPath}/Download" }, { device.isSet }) { actions.notify(it) }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.cameBack()
        onStopOrDispose { viewModel.left() }
    }
    val activity = LocalActivity.current as? ComponentActivity
    val scope = rememberCoroutineScope()
    val title = stringResource(R.string.vault_prompt)
    val asPhone = { act: () -> Unit -> if (activity != null) scope.launch { if (device.confirm(activity, title)) act() } }
    // Once by itself, then only on request.
    var asked by rememberSaveable { mutableStateOf(false) }
    val opensWithPhone = (state.vault as? VaultState.Locked)?.withPhone == true
    LaunchedEffect(opensWithPhone) { if (opensWithPhone && !asked && backup == null) { asked = true; asPhone(viewModel::unlockWithPhone) } }
    VaultScreen(
        state, device.isSet,
        VaultActions(
            back = dropUnlessResumed { nav.popBackStack() }, typed = viewModel::typed, create = viewModel::create, unlock = viewModel::unlock,
            unlockWithPhone = { asPhone(viewModel::unlockWithPhone) }, usePhone = { on -> if (on) asPhone { viewModel.usePhone(true) } else viewModel.usePhone(false) }, declinePhone = viewModel::declinePhone,
            changePassword = viewModel::changePassword, lockPending = { askToNotify(); viewModel.lockPending() }, dropPending = viewModel::dropPending,
            takeOut = { askToNotify(); viewModel.takeOut(it) }, delete = viewModel::delete, backUp = { askToNotify(); viewModel.backUp() }, restore = viewModel::restore, dropBackup = viewModel::dropBackup,
            open = { file -> viewModel.openElsewhere(file) { copy -> if (!intents.start { intents.view(copy) }) actions.notify(noAppFor(copy)) } }, read = viewModel::read,
        ),
        cover = { content ->
            DisposableEffect(content) {
                curtain.content = content
                onDispose { curtain.content = null }
            }
        },
    )
}

/** A PDF in utiefile's own reader. */
@Composable
internal fun Pdf(path: String, nav: NavHostController, container: AppContainer, actions: FileActionsViewModel, intents: FileIntents) {
    val viewModel = viewModel { PdfViewModel(container.scope, pdfPasswordsWork) { password -> openPdf(File(path), password) } }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val file = remember(path) { File(path).let { FileEntry(path, it.name, isDirectory = false, it.length(), it.lastModified()) } }
    PdfScreen(
        file.name, state, viewModel::page,
        PdfActions(
            back = dropUnlessResumed { nav.popBackStack() }, unlock = viewModel::unlock,
            share = { if (!intents.start { intents.share(listOf(file)) }) actions.notify(UiText(R.string.share_failed)) },
            openElsewhere = { if (!intents.start { intents.view(file) }) actions.notify(noAppFor(file)) },
        ),
    )
}
