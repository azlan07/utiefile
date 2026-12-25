package id.rak.app.ui.files

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import id.rak.app.R
import id.rak.app.ui.components.EmptyState
import id.rak.app.ui.components.ScreenColumn

/** Phase 1: the access request. The folder browser replaces the granted state in phase 2. */
@Composable
fun FilesScreen(hasAccess: Boolean, blocked: Boolean, onGrant: () -> Unit) {
    ScreenColumn(stringResource(R.string.tab_files)) {
        if (hasAccess) {
            EmptyState(stringResource(R.string.files_soon_title), stringResource(R.string.files_soon_body))
        } else {
            EmptyState(
                stringResource(R.string.files_access_title),
                stringResource(if (blocked) R.string.permission_blocked else R.string.files_access_body),
                action = stringResource(R.string.action_grant_files),
                onAction = onGrant,
            )
        }
    }
}
