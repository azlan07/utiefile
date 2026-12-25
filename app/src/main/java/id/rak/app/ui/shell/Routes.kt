package id.rak.app.ui.shell

import id.rak.app.ui.components.DockTab

object Routes {
    const val HOME = "home"
    const val FILES = "files"
    const val MUSIC = "music"
    const val SETTINGS = "settings"
}

val DockTab.route
    get() = when (this) {
        DockTab.Home -> Routes.HOME
        DockTab.Files -> Routes.FILES
        DockTab.Music -> Routes.MUSIC
    }

/** Null on screens that cover the dock, such as settings. */
fun tabFor(route: String?): DockTab? = DockTab.entries.firstOrNull { it.route == route }
