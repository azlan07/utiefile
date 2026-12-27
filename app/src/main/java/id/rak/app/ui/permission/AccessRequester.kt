package id.rak.app.ui.permission

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.lifecycle.compose.LifecycleResumeEffect
import id.rak.app.core.NEARBY
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import id.rak.app.core.Permissions

/** The two things a screen can ask for, whatever the Android version does behind them. */
@Stable
class AccessRequester(
    val requestFiles: () -> Unit,
    val requestAudio: () -> Unit,
    /** Android no longer shows its dialog, so the buttons lead to app settings and the UI should say so. */
    val filesBlocked: Boolean,
    val audioBlocked: Boolean,
)

/** [onAnswer] runs after a dialog closes; answers given on a system screen arrive with the next resume. */
@Composable
fun rememberAccessRequester(permissions: Permissions, onAnswer: (audioGranted: Boolean) -> Unit): AccessRequester {
    val activity = LocalActivity.current
    val answered by rememberUpdatedState(onAnswer)
    var blocked by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val dialog = rememberLauncherForActivityResult(RequestMultiplePermissions()) { result ->
        blocked = result.filter { (name, granted) -> !granted && activity?.shouldShowRequestPermissionRationale(name) == false }.keys.toList()
        answered(result[permissions.audioPermission] == true)
    }
    val filesBlocked = permissions.fileRuntimePermissions.any { it in blocked }
    val audioBlocked = permissions.audioPermission in blocked
    return remember(permissions, activity, filesBlocked, audioBlocked) {
        AccessRequester(
            requestFiles = {
                if (permissions.fileRuntimePermissions.isEmpty() || filesBlocked) {
                    activity?.openFirst(permissions.allFilesScreens())
                } else {
                    dialog.launch(permissions.fileRuntimePermissions.toTypedArray())
                }
            },
            requestAudio = {
                when {
                    permissions.current().audio -> answered(true)
                    audioBlocked -> activity?.openFirst(listOf(permissions.appSettings()))
                    else -> dialog.launch(arrayOf(permissions.audioPermission))
                }
            },
            filesBlocked = filesBlocked,
            audioBlocked = audioBlocked,
        )
    }
}

private fun Activity.openFirst(screens: List<Intent>) {
    for (screen in screens) {
        try {
            startActivity(screen)
            return
        } catch (_: ActivityNotFoundException) {
            // Not on this phone: try the next, more general screen.
        }
    }
}

/** Null once other devices on the same Wi-Fi may be reached, otherwise what asks for that. When Android no longer shows its dialog, it leads to the settings. */
@Composable
fun rememberNearbyRequest(permissions: Permissions, onGranted: () -> Unit = {}): (() -> Unit)? {
    val activity = LocalActivity.current
    var granted by remember { mutableStateOf(permissions.nearby) }
    LifecycleResumeEffect(permissions) {
        granted = permissions.nearby
        onPauseOrDispose { }
    }
    val answered by rememberUpdatedState(onGranted)
    val dialog = rememberLauncherForActivityResult(RequestPermission()) { answer ->
        granted = answer
        if (answer) answered() else if (activity?.shouldShowRequestPermissionRationale(NEARBY) == false) activity.openFirst(listOf(permissions.appSettings()))
    }
    return if (granted) null else ({ dialog.launch(NEARBY) })
}
