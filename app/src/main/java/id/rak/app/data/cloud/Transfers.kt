package id.rak.app.data.cloud

import id.rak.app.data.db.TransferEntity
import id.rak.app.data.files.Ask
import id.rak.app.data.files.PathChange
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink

private const val CHUNK = 64 * 1024

/** The phone's side of a transfer has failed. Trying again would not help. */
class LocalFailure(cause: IOException) : IOException(cause.message, cause)

/** Google wants to see the owner before it goes on. */
class SignInNeeded : IOException("Sign in needed")

/** [Already] is a file that the other side had before. */
enum class Sent { Done, Already, Skipped }

/** A service that files can go to and come from. Everything may be called again after a broken connection and goes on from there. */
interface Remote {
    val service: String

    /** Whether [item] stands for something that has to be looked into first, like a folder. */
    fun isClosed(item: TransferEntity): Boolean

    /** What a closed [item] stands for. A folder is made on the other side for its files, which come back with their place in it. */
    suspend fun open(item: TransferEntity, onChange: suspend (PathChange) -> Unit): List<TransferEntity>

    suspend fun send(item: TransferEntity, file: File, ask: Ask, onBytes: (sent: Long) -> Unit): Sent

    suspend fun fetch(item: TransferEntity, part: File, onBytes: (received: Long) -> Unit)
}

/** Adds to [part] what is still missing. */
internal suspend fun CloudHttp.download(url: String, part: File, onBytes: (Long) -> Unit) = withContext(Dispatchers.IO) {
    val have = part.length()
    val request = Request.Builder().url(url).header("Accept-Encoding", "identity").apply { if (have > 0) header("Range", "bytes=$have-") }.build()
    call(request).use { response ->
        // Asked for what lies behind the end: everything is here already.
        if (response.code == 416 && have > 0 && response.header("Content-Range") == "bytes */$have") return@use
        if (!response.isSuccessful) throw HttpFailure(response.code, response.peekBody(4_000).string())
        val goesOn = response.code == 206
        var received = if (goesOn) have else 0
        val expected = response.body.contentLength().let { if (it < 0) null else received + it }
        val input = response.body.byteStream()
        val output = try { FileOutputStream(part, goesOn) } catch (error: IOException) { throw LocalFailure(error) }
        output.use {
            val buffer = ByteArray(CHUNK)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                try { output.write(buffer, 0, count) } catch (error: IOException) { throw LocalFailure(error) }
                received += count
                onBytes(received)
            }
        }
        if (expected != null && received != expected) throw IOException("The connection ended early")
    }
}

/** [file] from [offset] to its end. */
internal class FileBody(private val file: File, private val offset: Long, type: String, private val onBytes: (Long) -> Unit) : RequestBody() {
    private val length = file.length() - offset
    private val type: MediaType = type.toMediaType()

    override fun contentType() = type
    override fun contentLength() = length

    /** What has arrived of it is asked for first, so nothing is sent twice behind our back. */
    override fun isOneShot() = true

    override fun writeTo(sink: BufferedSink) {
        fun <T> local(act: () -> T): T = try { act() } catch (error: IOException) { throw LocalFailure(error) }
        local { RandomAccessFile(file, "r") }.use { input ->
            local { input.seek(offset) }
            val buffer = ByteArray(CHUNK)
            var left = length
            while (left > 0) {
                val count = local { input.read(buffer, 0, minOf(left, CHUNK.toLong()).toInt()) }
                if (count < 0) throw LocalFailure(IOException("${file.name} got shorter"))
                sink.write(buffer, 0, count)
                left -= count
                onBytes(offset + length - left)
            }
        }
    }
}
