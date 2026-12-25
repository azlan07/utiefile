package id.rak.app.ui.music

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import id.rak.app.R
import id.rak.app.ui.components.EmptyState
import id.rak.app.ui.components.ScreenColumn

/** Phase 1: the access request. The library replaces the granted state in phase 3. */
@Composable
fun MusicScreen(hasAccess: Boolean, blocked: Boolean, onGrant: () -> Unit) {
    ScreenColumn(stringResource(R.string.tab_music)) {
        if (hasAccess) {
            EmptyState(stringResource(R.string.music_soon_title), stringResource(R.string.music_soon_body))
        } else {
            EmptyState(
                stringResource(R.string.music_access_title),
                stringResource(if (blocked) R.string.permission_blocked else R.string.music_access_body),
                action = stringResource(R.string.action_grant_music),
                onAction = onGrant,
            )
        }
    }
}
