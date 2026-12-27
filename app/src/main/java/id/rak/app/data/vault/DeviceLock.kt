package id.rak.app.data.vault

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.annotation.RequiresApi
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** Opens the vault with whatever opens the phone: finger, face, PIN or pattern. */
interface DeviceLock {
    /** False on a phone without any lock screen. */
    val isSet: Boolean

    /** Shows Android's own question. True when the owner answered it. */
    suspend fun confirm(activity: ComponentActivity, title: String): Boolean

    /** Only works shortly after [confirm]. Null when this phone's key store refuses. */
    fun wrap(master: ByteArray): ByteArray?

    /** Null when the key is gone, for example after the lock screen was switched off. */
    fun unwrap(wrapped: ByteArray): ByteArray?

    fun forget()
}

class PhoneLock(private val context: Context) : DeviceLock {
    private val keyguard get() = context.getSystemService(KeyguardManager::class.java)

    override val isSet: Boolean get() = keyguard.isDeviceSecure

    override suspend fun confirm(activity: ComponentActivity, title: String): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) prompt(activity, title) else askKeyguard(activity, title)

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun prompt(activity: ComponentActivity, title: String) = suspendCancellableCoroutine { waiting ->
        val signal = CancellationSignal()
        waiting.invokeOnCancellation { signal.cancel() }
        BiometricPrompt.Builder(activity).setTitle(title).setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL).build().authenticate(
            signal, activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { if (waiting.isActive) waiting.resume(true) }
                override fun onAuthenticationError(code: Int, text: CharSequence?) { if (waiting.isActive) waiting.resume(false) }
            },
        )
    }

    /** Before Android 11 the prompt cannot ask for a PIN by itself; the lock screen can, and takes a finger too. */
    @Suppress("DEPRECATION")
    private suspend fun askKeyguard(activity: ComponentActivity, title: String): Boolean {
        val question = keyguard.createConfirmDeviceCredentialIntent(title, null) ?: return false
        return suspendCancellableCoroutine { waiting ->
            val launcher = activity.activityResultRegistry.register("vault-${UUID.randomUUID()}", StartActivityForResult()) { answer ->
                if (waiting.isActive) waiting.resume(answer.resultCode == Activity.RESULT_OK)
            }
            waiting.invokeOnCancellation { activity.runOnUiThread(launcher::unregister) }
            launcher.launch(question)
        }
    }

    override fun wrap(master: ByteArray): ByteArray? = quietly {
        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.ENCRYPT_MODE, newKey())
        cipher.iv + cipher.doFinal(master)
    }

    override fun unwrap(wrapped: ByteArray): ByteArray? = quietly {
        val key = store().getKey(ALIAS, null) as? SecretKey ?: return null
        Cipher.getInstance(ALGORITHM).run {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, wrapped, 0, IV))
            doFinal(wrapped, IV, wrapped.size - IV)
        }
    }

    override fun forget() { quietly { store().deleteEntry(ALIAS) } }

    private fun store() = KeyStore.getInstance(STORE).apply { load(null) }

    private fun newKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256)
            .setUserAuthenticationRequired(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) spec.setUserAuthenticationParameters(VALID_SECONDS, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
        else @Suppress("DEPRECATION") spec.setUserAuthenticationValidityDurationSeconds(VALID_SECONDS)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply { init(spec.build()) }.generateKey()
    }

    /** Key stores of cheap phones fail in more ways than documented. The password always works. */
    private inline fun <T> quietly(act: () -> T): T? = try {
        act()
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: ProviderException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val ALIAS = "rak.vault"
        const val ALGORITHM = "AES/GCM/NoPadding"
        const val IV = 12
        const val VALID_SECONDS = 30
    }
}
