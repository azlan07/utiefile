package id.rak.app.ui.shell

import android.net.Uri
import id.rak.app.ui.components.DockTab

object Routes {
    const val HOME = "home"
    const val FILES = "files"
    const val MUSIC = "music"
    const val SETTINGS = "settings"
    const val TRASH = "trash"

    const val PATH = "path"
    const val FOLDER = "folder?$PATH={$PATH}"

    /** Every folder is a destination of its own, so back and scroll positions work by themselves. */
    fun folder(path: String) = "folder?$PATH=${Uri.encode(path)}"
}

val DockTab.route
    get() = when (this) {
        DockTab.Home -> Routes.HOME
        DockTab.Files -> Routes.FILES
        DockTab.Music -> Routes.MUSIC
    }

/** Null on screens that cover the dock, such as settings. */
fun tabFor(route: String?): DockTab? = if (route == Routes.FOLDER) DockTab.Files else DockTab.entries.firstOrNull { it.route == route }
