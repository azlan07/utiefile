package id.rak.app.ui.shell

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import id.rak.app.AppContainer
import id.rak.app.core.Access
import id.rak.app.ui.components.Dock
import id.rak.app.ui.components.DockTab
import id.rak.app.ui.files.FilesScreen
import id.rak.app.ui.home.HomeScreen
import id.rak.app.ui.music.MusicScreen
import id.rak.app.ui.permission.AccessRequester
import id.rak.app.ui.permission.PermissionScreen
import id.rak.app.ui.permission.rememberAccessRequester
import id.rak.app.ui.settings.SettingsScreen
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakMotion

/** Decides between the first screen and the app itself. */
@Composable
fun RakRoot(state: AppUiState?, app: AppViewModel, container: AppContainer) {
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
                    RakShell(state.access, requester, container)
                }
            }
        }
    }
}

@Composable
private fun RakShell(access: Access, requester: AccessRequester, container: AppContainer) {
    val nav = rememberNavController()
    // Someone who chose music only should land on music, not on an empty File world.
    val start = rememberSaveable { if (access.audio && !access.files) Routes.MUSIC else Routes.HOME }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: start
    var lastTab by remember { mutableStateOf(DockTab.Home) }
    val tab = tabFor(route)?.also { lastTab = it }

    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .weight(1f)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        ) {
            NavHost(
                nav, start, Modifier.fillMaxSize(),
                enterTransition = { fadeIn(RakMotion.fade()) },
                exitTransition = { fadeOut(RakMotion.fade()) },
            ) {
                composable(Routes.HOME) {
                    HomeScreen(container.storage, onSettings = dropUnlessResumed { nav.navigate(Routes.SETTINGS) })
                }
                composable(Routes.FILES) { FilesScreen(access.files, requester.filesBlocked, requester.requestFiles) }
                composable(Routes.MUSIC) { MusicScreen(access.audio, requester.audioBlocked, requester.requestAudio) }
                composable(Routes.SETTINGS) {
                    SettingsScreen(container.settings, onBack = dropUnlessResumed { nav.popBackStack() })
                }
            }
        }
        AnimatedVisibility(tab != null, enter = expandVertically(RakMotion.player()), exit = shrinkVertically(RakMotion.player())) {
            Dock(lastTab, onTab = nav::openTab, player = null)
        }
    }
}

/** Each tab keeps its own back stack and scroll position; back from any tab returns to the start tab. */
private fun NavHostController.openTab(tab: DockTab) = navigate(tab.route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
