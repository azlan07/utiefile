package id.rak.app.data.cloud.drive

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import id.rak.app.data.cloud.CloudSite
import id.rak.app.data.cloud.Credential
import id.rak.app.data.cloud.SignInNeeded
import id.rak.app.data.prefs.CloudSettings
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

enum class SignInTrouble { NoPlayServices, NotSetUp, Offline, Cancelled, Unknown }

/** Google's answer to a request for access. */
sealed interface Grant {
    class Token(val value: String) : Grant
    /** Google wants to show its own screen first. */
    class Ask(val screen: PendingIntent) : Grant
    data class Refused(val trouble: SignInTrouble) : Grant
}

interface GoogleAccess {
    /** Without any screen when the owner has agreed before. */
    suspend fun authorize(): Grant
    /** What came back from Google's screen. */
    fun resultOf(data: Intent?): Grant
    suspend fun forget(token: String)
    /** False when Google could not be told. */
    suspend fun revoke(account: String): Boolean
}

/** Keeps the short-lived token, in memory only (SECURITY §5). */
class DriveAuth(private val google: GoogleAccess, private val settings: CloudSettings, private val at: HttpUrl = "https://$DRIVE_HOST/".toHttpUrl()) : CloudSite {
    private val lock = Mutex()
    private var token: String? = null
    private val _needsSignIn = MutableStateFlow(false)

    /** Google has withdrawn the access. What is on screen may stay (AC-18-5). */
    val needsSignIn: StateFlow<Boolean> = _needsSignIn.asStateFlow()

    override val host = DRIVE_HOST
    override fun origin() = at
    override fun credential(refused: Credential?) = runBlocking { Credential("Authorization", "Bearer ${current(refused?.value?.removePrefix("Bearer "))}") }

    private suspend fun current(refused: String?): String = lock.withLock {
        token?.let { if (it != refused) return it }
        if (refused != null) google.forget(refused)
        token = null
        when (val grant = google.authorize()) {
            is Grant.Token -> take(grant)
            is Grant.Ask -> { _needsSignIn.value = true; throw SignInNeeded() }
            is Grant.Refused -> if (grant.trouble == SignInTrouble.Offline) throw IOException("Google is out of reach") else { _needsSignIn.value = true; throw SignInNeeded() }
        }
    }

    private fun take(grant: Grant.Token): String {
        token = grant.value
        _needsSignIn.value = false
        return grant.value
    }

    /** The answer to a tap on "Hubungkan" or "Masuk lagi". Follow [Grant.Ask] with [finish]. */
    suspend fun begin(whoAmI: suspend () -> String): Grant = settle(google.authorize(), whoAmI)

    suspend fun finish(data: Intent?, whoAmI: suspend () -> String): Grant = settle(google.resultOf(data), whoAmI)

    private suspend fun settle(grant: Grant, whoAmI: suspend () -> String): Grant {
        if (grant !is Grant.Token) return grant
        lock.withLock { take(grant) }
        return try {
            if (settings.setDriveAccount(whoAmI())) grant else Grant.Refused(SignInTrouble.Unknown)
        } catch (_: SignInNeeded) {
            Grant.Refused(SignInTrouble.Unknown)
        } catch (_: IOException) {
            Grant.Refused(SignInTrouble.Offline)
        }
    }

    /** Returns when the owner has signed in again. */
    suspend fun awaitSignIn() { needsSignIn.first { !it } }

    /** False when Google could not be told; on this phone everything is forgotten either way. */
    suspend fun disconnect(): Boolean {
        val account = settings.driveAccount.first()
        val told = account != null && google.revoke(account)
        lock.withLock { token = null }
        _needsSignIn.value = false
        settings.setDriveAccount(null)
        return told
    }
}

/** Google Play services do the asking. utiefile never sees a password. */
class PlayGoogleAccess(context: Context) : GoogleAccess {
    private val client = Identity.getAuthorizationClient(context)
    private val scopes = listOf(Scope("https://www.googleapis.com/auth/drive"))

    override suspend fun authorize(): Grant = asking { grantOf(client.authorize(AuthorizationRequest.builder().setRequestedScopes(scopes).build()).await()) }

    override fun resultOf(data: Intent?): Grant = try {
        grantOf(client.getAuthorizationResultFromIntent(data))
    } catch (error: ApiException) {
        Grant.Refused(error.trouble)
    }

    override suspend fun forget(token: String) {
        asking { client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await(); Grant.Refused(SignInTrouble.Unknown) }
    }

    override suspend fun revoke(account: String): Boolean = try {
        client.revokeAccess(RevokeAccessRequest.builder().setAccount(Account(account, "com.google")).setScopes(scopes).build()).await()
        true
    } catch (_: ApiException) {
        false
    }

    private fun grantOf(result: AuthorizationResult): Grant {
        val screen = result.pendingIntent
        val token = result.accessToken
        return when {
            result.hasResolution() && screen != null -> Grant.Ask(screen)
            token != null -> Grant.Token(token)
            else -> Grant.Refused(SignInTrouble.Unknown)
        }
    }

    private inline fun asking(ask: () -> Grant): Grant = try { ask() } catch (error: ApiException) { Grant.Refused(error.trouble) }

    private val ApiException.trouble get() = when (statusCode) {
        CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.TIMEOUT -> SignInTrouble.Offline
        CommonStatusCodes.CANCELED -> SignInTrouble.Cancelled
        // Package name and signature are not known to the owner's Google Cloud project.
        CommonStatusCodes.DEVELOPER_ERROR -> SignInTrouble.NotSetUp
        CommonStatusCodes.API_NOT_CONNECTED -> SignInTrouble.NoPlayServices
        else -> SignInTrouble.Unknown
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { waiting ->
    addOnSuccessListener { waiting.resumeWith(Result.success(it)) }
    addOnFailureListener { waiting.resumeWith(Result.failure(it)) }
    addOnCanceledListener { waiting.cancel() }
}
