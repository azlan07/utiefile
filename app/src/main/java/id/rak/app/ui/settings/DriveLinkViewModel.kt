package id.rak.app.ui.settings

import android.app.PendingIntent
import android.content.Intent
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.data.cloud.drive.DriveAuth
import id.rak.app.data.cloud.drive.Grant
import id.rak.app.data.cloud.drive.SignInTrouble
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class DriveLinkState(
    val account: String? = null,
    val needsSignIn: Boolean = false,
    /** Google is thinking, or shows its own screen. */
    val busy: Boolean = false,
    val trouble: SignInTrouble? = null,
    /** What Google called it. */
    val code: String? = null,
    /** Google could not be told about the last goodbye. */
    val notRevoked: Boolean = false,
    /** Google's own screen, to be opened now. */
    val ask: PendingIntent? = null,
)

/** Signing in to Google Drive and out again. */
class DriveLinkViewModel(private val auth: DriveAuth, account: Flow<String?>, private val whoAmI: suspend () -> String, private val forget: suspend () -> Boolean) : ViewModel() {
    private val own = MutableStateFlow(DriveLinkState())

    /** Null until it is known whether Drive is connected. */
    val state: StateFlow<DriveLinkState?> = combine(own, account, auth.needsSignIn) { own, account, asks -> own.copy(account = account, needsSignIn = asks) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun signIn() {
        if (own.value.busy) return
        own.value = DriveLinkState(busy = true)
        viewModelScope.launch { take(auth.begin(whoAmI)) }
    }

    /** The screen of [DriveLinkState.ask] is on its way. */
    fun asked() = own.update { it.copy(ask = null) }

    fun finish(answer: Intent?) {
        viewModelScope.launch { take(auth.finish(answer, whoAmI)) }
    }

    fun disconnect() {
        if (own.value.busy) return
        own.value = DriveLinkState(busy = true)
        viewModelScope.launch { own.value = DriveLinkState(notRevoked = !forget()) }
    }

    private fun take(grant: Grant) {
        own.value = when (grant) {
            is Grant.Token -> DriveLinkState()
            is Grant.Ask -> DriveLinkState(busy = true, ask = grant.screen)
            is Grant.Refused -> DriveLinkState(trouble = grant.trouble, code = grant.code)
        }
    }
}
