package id.rak.app.data.vault

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What the locked file was before. It is encrypted together with the content. */
@Serializable
data class LockedMeta(val name: String, val dir: String, val size: Long, val modifiedAt: Long)

/** The file was changed, cut short, or locked with another key. */
class DamagedException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * One locked file (SECURITY §7):
 *
 *     "UTK1" | salt, 16 bytes | length of the metadata, 4 bytes | pieces
 *
 * Metadata and content are one stream, cut into pieces of 64 KB. Each piece is sealed with AES-256-GCM under a key that
 * only this file has. The number of the piece and whether it is the last one are part of the nonce, and the head is part
 * of every seal: pieces cannot be changed, swapped, left out or moved to another file without being noticed.
 */
object VaultFormat {
    const val PIECE = 64 * 1024
    private const val TAG = 16
    private const val SALT = 16
    private const val HEAD = 4 + SALT + 4
    private const val MAX_META = PIECE
    private val MAGIC = "UTK1".toByteArray()

    /** Writes [content] to [output] and closes neither. [onBytes] tells how much of the content went through. */
    @Throws(IOException::class)
    fun lock(master: ByteArray, meta: LockedMeta, content: InputStream, output: OutputStream, onBytes: (Int) -> Unit = {}) {
        val about = Json.encodeToString(LockedMeta.serializer(), meta).toByteArray()
        if (about.size > MAX_META) throw IOException("Name is too long")
        val salt = ByteArray(SALT).also(SecureRandom()::nextBytes)
        val head = ByteBuffer.allocate(HEAD).put(MAGIC).put(salt).putInt(about.size).array()
        output.write(head)
        val seal = Seal(master, head, Cipher.ENCRYPT_MODE)
        var piece = ByteArray(PIECE)
        var next = ByteArray(PIECE)
        var filled = about.size.coerceAtMost(PIECE)
        about.copyInto(piece, 0, 0, filled)
        filled += content.fill(piece, filled, onBytes)
        while (true) {
            // Whether a piece is the last one only shows when the next one is empty.
            val more = if (filled == PIECE) content.fill(next, 0, onBytes) else 0
            output.write(seal.piece(piece, filled, isLast = more == 0))
            if (more == 0) return
            piece = next.also { next = piece }
            filled = more
        }
    }

    /** The metadata alone, from the first piece. */
    @Throws(IOException::class)
    fun meta(master: ByteArray, input: InputStream): LockedMeta = open(master, input).first

    /** Metadata and content. The content throws [DamagedException] where something is wrong, so what was read before that must not be kept. */
    @Throws(IOException::class)
    fun open(master: ByteArray, input: InputStream): Pair<LockedMeta, InputStream> {
        val head = ByteArray(HEAD)
        try { DataInputStream(input).readFully(head) } catch (error: EOFException) { throw DamagedException("Too short", error) }
        if (!head.copyOf(MAGIC.size).contentEquals(MAGIC)) throw DamagedException("Not a locked file")
        val length = ByteBuffer.wrap(head, 4 + SALT, 4).int
        if (length !in 2..MAX_META) throw DamagedException("Impossible length")
        val content = Opened(input, Seal(master, head, Cipher.DECRYPT_MODE))
        val about = ByteArray(length)
        try { DataInputStream(content).readFully(about) } catch (error: EOFException) { throw DamagedException("Too short", error) }
        val meta = try {
            Json.decodeFromString(LockedMeta.serializer(), String(about))
        } catch (error: SerializationException) {
            throw DamagedException("Unreadable metadata", error)
        }
        return meta to content
    }

    internal fun hmac(key: ByteArray, vararg parts: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); parts.forEach(::update); doFinal() }

    /** Fills [into] from [start] on, as far as there is something. */
    private fun InputStream.fill(into: ByteArray, start: Int, onBytes: (Int) -> Unit): Int {
        var at = start
        while (at < into.size) {
            val count = read(into, at, into.size - at)
            if (count < 0) break
            at += count
            onBytes(count)
        }
        return at - start
    }

    private class Seal(master: ByteArray, private val head: ByteArray, private val mode: Int) {
        private val key = SecretKeySpec(hmac(master, head.copyOfRange(4, 4 + SALT)), "AES")
        private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        private var number = 0L

        fun piece(bytes: ByteArray, length: Int, isLast: Boolean): ByteArray = try {
            val nonce = ByteBuffer.allocate(12).putInt(0).putLong(number++ shl 1 or if (isLast) 1 else 0).array()
            cipher.init(mode, key, GCMParameterSpec(TAG * 8, nonce))
            cipher.updateAAD(head)
            cipher.doFinal(bytes, 0, length)
        } catch (error: GeneralSecurityException) {
            throw DamagedException("Seal is broken", error)
        }
    }

    private class Opened(private val input: InputStream, private val seal: Seal) : InputStream() {
        private var sealed = ByteArray(PIECE + TAG)
        private var next = ByteArray(PIECE + TAG)
        private var filled = input.fill(sealed, 0) { }
        private var plain = ByteArray(0)
        private var at = 0
        private var done = false

        private fun advance(): Boolean {
            while (at == plain.size) {
                if (done) return false
                val more = if (filled == sealed.size) input.fill(next, 0) { } else 0
                plain = seal.piece(sealed, filled, isLast = more == 0)
                at = 0
                done = more == 0
                sealed = next.also { next = sealed }
                filled = more
            }
            return true
        }

        override fun read(): Int = if (advance()) plain[at++].toInt() and 0xFF else -1

        override fun read(into: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (!advance()) return -1
            val count = minOf(length, plain.size - at)
            plain.copyInto(into, offset, at, at + count)
            at += count
            return count
        }

        override fun close() = input.close()
    }
}

/** Everything at once, for a picture that is only looked at. */
internal fun InputStream.readWhole(expected: Long): ByteArray = ByteArrayOutputStream(expected.coerceIn(0, 64L * 1024 * 1024).toInt()).also { copyTo(it, VaultFormat.PIECE) }.toByteArray()
