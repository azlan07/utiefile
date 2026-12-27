package id.rak.app.ui.shell

import android.net.Uri
import id.rak.app.data.cloud.drive.DRIVE_ROOT
import id.rak.app.ui.components.DockTab
import id.rak.app.ui.settings.ImmichFix
import id.rak.app.ui.files.FileGroup
import id.rak.app.ui.music.MusicTab
import id.rak.app.ui.search.SearchFilter

object Routes {
    const val HOME = "home"
    const val FILES = "files"
    const val MUSIC = "music"
    const val SETTINGS = "settings"
    const val TRASH = "trash"
    const val CLEAN = "clean"
    const val DUPLICATES = "duplicates"
    /** The files come from [id.rak.app.AppContainer.sending]. */
    const val SHARE = "share"
    const val SOUND = "settings/sound"
    const val DRIVE_SETTINGS = "settings/drive"
    const val DRIVE_SEARCH = "drive/search"
    const val IMMICH = "immich"

    const val NAME = "name"
    const val ID = "id"
    /** What the owner comes to the connection page for, one of [ImmichFix]. */
    const val FIX = "fix"
    const val IMMICH_SETTINGS = "settings/immich?$FIX={$FIX}"
    const val DRIVE = "drive?$ID={$ID}"
    const val IMMICH_ALBUM = "immich/album?$ID={$ID}&$NAME={$NAME}"

    /** Every folder in Drive is a destination of its own, like those on the phone. */
    fun drive(folder: String = DRIVE_ROOT) = "drive?$ID=${Uri.encode(folder)}"

    fun immichSettings(fix: ImmichFix? = null) = "settings/immich" + if (fix == null) "" else "?$FIX=${fix.name}"

    fun immichAlbum(id: String, name: String) = "immich/album?$ID=${Uri.encode(id)}&$NAME=${Uri.encode(name)}"

    const val PATH = "path"
    /** A file to scroll to and to point out. */
    const val SHOW = "show"
    const val FOLDER = "folder?$PATH={$PATH}&$SHOW={$SHOW}"

    const val TAB = "tab"
    const val KEY = "key"
    const val GROUP = "songs/{$TAB}?$KEY={$KEY}"

    /** Every folder is a destination of its own, so back and scroll positions work by themselves. */
    fun folder(path: String, show: String? = null) = "folder?$PATH=${Uri.encode(path)}" + if (show == null) "" else "&$SHOW=${Uri.encode(show)}"

    const val LIST = "list/{$NAME}"
    const val SEARCH = "search?$NAME={$NAME}"
    /** What is to be locked comes from [id.rak.app.AppContainer.locking], [PATH] is a backup to restore. */
    const val VAULT = "vault?$PATH={$PATH}"
    const val PDF = "pdf?$PATH={$PATH}"
    const val ZIP = "zip?$PATH={$PATH}"

    /** All files of one kind, wherever they lie. */
    fun list(group: FileGroup) = "list/${group.name}"

    fun search(filter: SearchFilter = SearchFilter.All) = "search?$NAME=${filter.name}"

    fun vault(backup: String? = null) = "vault" + if (backup == null) "" else "?$PATH=${Uri.encode(backup)}"

    fun pdf(path: String) = "pdf?$PATH=${Uri.encode(path)}"

    fun zip(path: String) = "zip?$PATH=${Uri.encode(path)}"

    /** Screens with files that can be selected. */
    val selectable = setOf(FILES, FOLDER, LIST, SEARCH, DRIVE, DRIVE_SEARCH)

    /** An album, an artist or a folder of songs. */
    fun group(tab: MusicTab, key: String) = "songs/${tab.name}?$KEY=${Uri.encode(key)}"
}

val DockTab.route
    get() = when (this) {
        DockTab.Home -> Routes.HOME
        DockTab.Files -> Routes.FILES
        DockTab.Music -> Routes.MUSIC
    }

/** Null on screens that cover the dock, such as settings. */
fun tabFor(route: String?): DockTab? = when (route) {
    Routes.FOLDER -> DockTab.Files
    Routes.GROUP -> DockTab.Music
    Routes.LIST, Routes.DRIVE, Routes.IMMICH, Routes.IMMICH_ALBUM -> DockTab.Home
    else -> DockTab.entries.firstOrNull { it.route == route }
}
