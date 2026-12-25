package id.rak.app.ui.shell

import android.net.Uri
import id.rak.app.ui.components.DockTab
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

    const val PATH = "path"
    /** A file to scroll to and to point out. */
    const val SHOW = "show"
    const val FOLDER = "folder?$PATH={$PATH}&$SHOW={$SHOW}"

    const val TAB = "tab"
    const val KEY = "key"
    const val GROUP = "songs/{$TAB}?$KEY={$KEY}"

    /** Every folder is a destination of its own, so back and scroll positions work by themselves. */
    fun folder(path: String, show: String? = null) = "folder?$PATH=${Uri.encode(path)}" + if (show == null) "" else "&$SHOW=${Uri.encode(show)}"

    const val NAME = "name"
    const val LIST = "list/{$NAME}"
    const val SEARCH = "search?$NAME={$NAME}"
    const val ZIP = "zip?$PATH={$PATH}"

    /** All files of one kind, wherever they lie. */
    fun list(group: FileGroup) = "list/${group.name}"

    fun search(filter: SearchFilter = SearchFilter.All) = "search?$NAME=${filter.name}"

    fun zip(path: String) = "zip?$PATH=${Uri.encode(path)}"

    /** Screens with files that can be selected. */
    val selectable = setOf(FILES, FOLDER, LIST, SEARCH)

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
    Routes.LIST -> DockTab.Home
    else -> DockTab.entries.firstOrNull { it.route == route }
}
