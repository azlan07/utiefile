package id.rak.app.data.cloud

import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

class FakeRequest(val method: String, val target: String, val headers: Map<String, String>, val body: ByteArray) {
    val path get() = target.substringBefore('?')
    val query: Map<String, String> get() = "http://x$target".toHttpUrl().let { url -> url.queryParameterNames.associateWith { url.queryParameter(it).orEmpty() } }
    val text get() = body.decodeToString()
    operator fun get(header: String) = headers[header.lowercase()]
}

/** [cutAfter] sends that much of the body, then the line goes dead. */
class FakeResponse(val code: Int = 200, val body: ByteArray = ByteArray(0), val headers: Map<String, String> = emptyMap(), val cutAfter: Int? = null) {
    constructor(code: Int, json: String, headers: Map<String, String> = emptyMap()) : this(code, json.toByteArray(), headers + ("Content-Type" to "application/json"))
}

/** A web server with one page of code: it can do what real ones only do on bad days. */
class FakeServer(private val answer: (FakeRequest) -> FakeResponse?) : AutoCloseable {
    private val socket = ServerSocket(0)
    val requests = CopyOnWriteArrayList<FakeRequest>()
    val url: HttpUrl = "http://localhost:${socket.localPort}/".toHttpUrl()

    /** Reads only this much of the next request that has a body, then hangs up. */
    @Volatile var cutBodyAfter: Int? = null

    /** As if someone pulled the plug. */
    @Volatile var dead = false

    init {
        thread(isDaemon = true) {
            while (!socket.isClosed) {
                val client = try { socket.accept() } catch (_: java.io.IOException) { break }
                thread(isDaemon = true) { client.use { try { serve(it) } catch (_: java.io.IOException) { /* the other side left */ } } }
            }
        }
    }

    private fun serve(client: Socket) {
        if (dead) return
        val input = client.getInputStream().buffered()
        val (method, target) = input.line()?.split(' ') ?: return
        val headers = generateSequence { input.line()?.ifEmpty { null } }.associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
        val cut = cutBodyAfter
        val length = headers["content-length"]?.toInt()
        val body = when {
            headers["transfer-encoding"] == "chunked" -> input.chunked()
            length != null && length > 0 -> input.readNBytes(if (cut != null) minOf(cut, length) else length)
            else -> ByteArray(0)
        }
        val request = FakeRequest(method, target, headers, body)
        requests += request
        if (cut != null && length != null && length > cut) { cutBodyAfter = null; partial?.invoke(request); return }
        val response = answer(request) ?: return // hangs up without a word
        val reason = "HTTP/1.1 ${response.code} X\r\n"
        val head = (response.headers + mapOf("Content-Length" to "${response.body.size}", "Connection" to "close")).entries.joinToString("") { "${it.key}: ${it.value}\r\n" }
        client.getOutputStream().apply {
            write((reason + head + "\r\n").toByteArray())
            if (method != "HEAD") write(response.body, 0, response.cutAfter ?: response.body.size)
            flush()
        }
    }

    /** What had arrived when the line was cut. */
    var partial: ((FakeRequest) -> Unit)? = null

    private fun InputStream.line(): String? {
        val out = StringBuilder()
        while (true) when (val c = read()) {
            -1 -> return out.toString().ifEmpty { null }
            '\n'.code -> return out.toString().trimEnd('\r')
            else -> out.append(c.toChar())
        }
    }

    private fun InputStream.chunked(): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        while (true) {
            val size = line()?.trim()?.toInt(16) ?: break
            if (size == 0) { line(); break }
            out.write(readNBytes(size)); line()
        }
        return out.toByteArray()
    }

    override fun close() = socket.close()
}
