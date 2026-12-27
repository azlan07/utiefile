package id.rak.app.data.vault

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val MIN_PASSWORD = 8

/**
 * The main key of a vault, wrapped by its password. It lies next to the locked files as `kunci.json`, and in every
 * backup, so the password alone is enough on any phone. [id] tells vaults apart without saying anything about the key.
 */
@Serializable
data class PasswordLock(val version: Int, val id: String, val rounds: Int, val salt: String, val nonce: String, val key: String) {

    /** Null for a wrong password, and for a file that nobody can open any more. Slow on purpose. */
    fun open(password: String): ByteArray? = try {
        if (version != VERSION || rounds !in 1..MAX_ROUNDS) return null
        val decoder = Base64.getDecoder()
        cipher(Cipher.DECRYPT_MODE, password, decoder.decode(salt), rounds, decoder.decode(nonce)).doFinal(decoder.decode(key)).takeIf { idOf(it) == id }
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    fun write(): ByteArray = Json.encodeToString(serializer(), this).toByteArray()

    companion object {
        private const val VERSION = 1
        private val reader = Json { ignoreUnknownKeys = true }
        /** What OWASP asks for PBKDF2 with HMAC-SHA256. */
        const val ROUNDS = 600_000
        /** A backup from a stranger must not keep the phone busy for hours. */
        private const val MAX_ROUNDS = 5_000_000

        fun newMaster() = ByteArray(32).also(SecureRandom()::nextBytes)

        fun of(master: ByteArray, password: String, rounds: Int = ROUNDS): PasswordLock {
            val salt = ByteArray(16).also(SecureRandom()::nextBytes)
            val nonce = ByteArray(12).also(SecureRandom()::nextBytes)
            val encoder = Base64.getEncoder()
            val wrapped = cipher(Cipher.ENCRYPT_MODE, password, salt, rounds, nonce).doFinal(master)
            return PasswordLock(VERSION, idOf(master), rounds, encoder.encodeToString(salt), encoder.encodeToString(nonce), encoder.encodeToString(wrapped))
        }

        fun read(bytes: ByteArray): PasswordLock? = try {
            reader.decodeFromString(serializer(), String(bytes))
        } catch (_: SerializationException) {
            null
        }

        fun idOf(master: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(VaultFormat.hmac(master, "utiefile vault id".toByteArray()).copyOf(12))

        private fun cipher(mode: Int, password: String, salt: ByteArray, rounds: Int, nonce: ByteArray): Cipher {
            // The same letter can be written in two ways, and keyboards differ.
            val letters = Normalizer.normalize(password, Normalizer.Form.NFC).toCharArray()
            val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(letters, salt, rounds, 256)).encoded
            return Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce)) }
        }
    }
}
