package id.rak.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/** Always the same function, doing what the newest [action] does. Rows that get it are not built again when only [action] is new. */
@Composable
fun <T> latest(action: (T) -> Unit): (T) -> Unit {
    val now by rememberUpdatedState(action)
    return remember { { now(it) } }
}
