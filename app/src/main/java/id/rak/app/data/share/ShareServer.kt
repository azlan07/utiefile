package id.rak.app.data.share

import id.rak.app.data.files.FileEntry
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class ShareItem(val path: String, val name: String, val size: Long, val isFolder: Boolean) {
    companion object {
        /** Files from different folders may have the same name; the other side must be able to tell them apart. */
        fun of(files: List<FileEntry>): List<ShareItem> {
            val taken = HashSet<String>()
            return files.map { file ->
                val stem = if (file.isDirectory) file.name else file.name.substringBeforeLast('.', file.name)
                val end = file.name.removePrefix(stem)
                val name = generateSequence(1) { it + 1 }.map { if (it == 1) file.name else "$stem ($it)$end" }.first { taken.add(it.lowercase()) }
                ShareItem(file.path, name, file.size, file.isDirectory)
            }
        }
    }
}

/** [active] downloads are running, [finished] have arrived whole, [bytes] went out in all. */
data class ShareTraffic(val active: Int = 0, val finished: Int = 0, val bytes: Long = 0)

/**
 * Hands [items] to whoever knows [code], as plain web pages (SECURITY §6). Requests never name a file, only its place in
 * the list, so nothing else on this phone can be asked for. It lives from construction to [close].
 */
class ShareServer(private val items: List<ShareItem>, private val page: (List<ShareItem>) -> String, private val addresses: () -> List<InetAddress>, val code: String = newCode()) : AutoCloseable {
    private val socket = open()
    val port: Int get() = socket.localPort

    private val clients = ConcurrentHashMap.newKeySet<Socket>()
    private val places = Semaphore(MAX_CLIENTS)
    private val _traffic = MutableStateFlow(ShareTraffic())
    val traffic: StateFlow<ShareTraffic> = _traffic.asStateFlow()

    init {
        thread(name = "share", isDaemon = true) {
            while (!socket.isClosed) {
                val client = try { socket.accept() } catch (_: IOException) { break }
                if (client.localAddress !in addresses() || !places.tryAcquire()) { quietly { client.close() }; continue }
                clients += client
                if (socket.isClosed) quietly { client.close() }
                thread(name = "share-client", isDaemon = true) {
                    try { client.use(::serve) } catch (_: IOException) { /* the other side left */ } finally { clients -= client; places.release() }
                }
            }
        }
    }

    fun urlAt(address: InetAddress) = "http://${address.hostAddress}:$port/$code/"

    override fun close() {
        quietly { socket.close() }
        clients.forEach { quietly { it.close() } }
    }

    private fun serve(client: Socket) {
        client.soTimeout = PATIENCE_MILLIS
        val request = readHead(client.getInputStream()) ?: return
        val out = BufferedOutputStream(client.getOutputStream(), BUFFER)
        val (method, target) = request.first().split(' ').takeIf { it.size == 3 } ?: return
        val withBody = method == "GET"
        if (!withBody && method != "HEAD") return out.answer(405, mapOf("Allow" to "GET, HEAD"))
        val parts = target.substringBefore('?').removePrefix("/").split('/')
        if (!MessageDigest.isEqual(parts.first().toByteArray(), code.toByteArray())) return out.answer(404)
        val item = parts.getOrNull(2)?.toIntOrNull()?.let(items::getOrNull)
        when {
            parts.size == 1 -> out.answer(302, mapOf("Location" to "/$code/")) // the links on the page need the last slash
            parts.size == 2 && parts[1].isEmpty() -> {
                val html = page(items).toByteArray()
                out.answer(200, mapOf("Content-Type" to "text/html; charset=utf-8", "Content-Length" to "${html.size}", "Content-Security-Policy" to "default-src 'none'; style-src 'unsafe-inline'"))
                if (withBody) out.write(html)
                out.flush()
            }
            parts.size == 2 && parts[1] == "all" && items.size > 1 -> out.zip("utiefile", items, withBody)
            parts.size == 3 && parts[1] == "z" && item?.isFolder == true -> out.zip(item.name, listOf(item), withBody)
            parts.size == 3 && parts[1] == "f" && item?.isFolder == false -> out.file(item, request.firstNotNullOfOrNull { it.header("range") }, withBody)
            else -> out.answer(404)
        }
    }

    private fun OutputStream.file(item: ShareItem, range: String?, withBody: Boolean) {
        val file = try { RandomAccessFile(File(item.path), "r") } catch (_: IOException) { return answer(410) }
        file.use {
            val size = file.length()
            val wanted = range?.let { rangeOf(it, size) }
            if (wanted != null && wanted.isEmpty()) return answer(416, mapOf("Content-Range" to "bytes */$size"))
            val part = wanted ?: 0 until size
            val length = part.last - part.first + 1
            val headers = attachment(item.name) + mapOf("Content-Type" to "application/octet-stream", "Content-Length" to "$length", "Accept-Ranges" to "bytes")
            if (wanted == null) answer(200, headers) else answer(206, headers + ("Content-Range" to "bytes ${part.first}-${part.last}/$size"))
            if (!withBody) return flush()
            counted {
                file.seek(part.first)
                val buffer = ByteArray(BUFFER)
                var left = length
                while (left > 0) {
                    val count = file.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                    if (count < 0) throw IOException("The file became shorter") // the length was promised, so hang up
                    write(buffer, 0, count)
                    sent(count)
                    left -= count
                }
                flush()
            }
        }
    }

    /** Made while it is sent, so it needs no space here. Nobody knows how long it will be: the closed line is its end. */
    private fun OutputStream.zip(name: String, wanted: List<ShareItem>, withBody: Boolean) {
        answer(200, attachment("$name.zip") + ("Content-Type" to "application/zip"))
        if (!withBody) return flush()
        counted {
            val zip = ZipOutputStream(this)
            zip.setLevel(Deflater.NO_COMPRESSION) // pictures and music do not get smaller, and Wi-Fi is quicker than the processor
            for (item in wanted) {
                val top = File(item.path).toPath()
                Files.walkFileTree(top, object : SimpleFileVisitor<Path>() {
                    private fun nameOf(path: Path) = if (path == top) item.name else "${item.name}/${top.relativize(path)}"

                    override fun preVisitDirectory(dir: Path, attributes: BasicFileAttributes): FileVisitResult {
                        zip.putNextEntry(ZipEntry("${nameOf(dir)}/").also { it.time = attributes.lastModifiedTime().toMillis() })
                        return FileVisitResult.CONTINUE
                    }

                    override fun visitFile(file: Path, attributes: BasicFileAttributes): FileVisitResult {
                        if (!attributes.isRegularFile) return FileVisitResult.CONTINUE // links are not followed
                        val input = try { Files.newInputStream(file) } catch (_: IOException) { return FileVisitResult.CONTINUE }
                        input.use {
                            zip.putNextEntry(ZipEntry(nameOf(file)).also { it.time = attributes.lastModifiedTime().toMillis() })
                            val buffer = ByteArray(BUFFER)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                zip.write(buffer, 0, count)
                                sent(count)
                            }
                        }
                        return FileVisitResult.CONTINUE
                    }

                    override fun visitFileFailed(file: Path, error: IOException) = FileVisitResult.CONTINUE
                })
            }
            zip.finish()
            flush()
        }
    }

    private fun counted(send: () -> Unit) {
        _traffic.update { it.copy(active = it.active + 1) }
        var whole = false
        try {
            send()
            whole = true
        } finally {
            _traffic.update { it.copy(active = it.active - 1, finished = it.finished + if (whole) 1 else 0) }
        }
    }

    private fun sent(count: Int) = _traffic.update { it.copy(bytes = it.bytes + count) }

    private fun OutputStream.answer(status: Int, headers: Map<String, String> = emptyMap()) {
        val all = SAFE + (if (status >= 300) mapOf("Content-Length" to "0") else emptyMap()) + headers
        write(("HTTP/1.1 $status ${REASONS[status]}\r\n" + all.entries.joinToString("") { "${it.key}: ${it.value}\r\n" } + "\r\n").toByteArray())
        if (status >= 300) flush()
    }

    companion object {
        private const val FAVOURITE_PORT = 8090
        private const val MAX_CLIENTS = 8
        private const val PATIENCE_MILLIS = 15_000
        private const val MAX_HEAD = 8 * 1024
        private const val BUFFER = 64 * 1024
        private val SAFE = mapOf("Connection" to "close", "Cache-Control" to "no-store", "X-Content-Type-Options" to "nosniff", "Referrer-Policy" to "no-referrer")
        private val REASONS = mapOf(200 to "OK", 206 to "Partial Content", 302 to "Found", 404 to "Not Found", 405 to "Method Not Allowed", 410 to "Gone", 416 to "Range Not Satisfiable")

        /** Without letters and digits that look alike, because it may have to be typed. Fifty bits, new every time. */
        private const val LETTERS = "abcdefghjkmnpqrstuvwxyz23456789"

        fun newCode(): String = SecureRandom().let { random -> String(CharArray(10) { LETTERS[random.nextInt(LETTERS.length)] }) }

        /** The same port each time is easier to type, but another app may have it. */
        private fun open(): ServerSocket = try { ServerSocket(FAVOURITE_PORT) } catch (_: IOException) { ServerSocket(0) }

        /** The request without its body. Null for anything that is not one. */
        internal fun readHead(input: InputStream): List<String>? {
            val head = StringBuilder()
            while (!head.endsWith("\r\n\r\n")) {
                val c = input.read()
                if (c < 0 || head.length >= MAX_HEAD) return null
                head.append(c.toChar())
            }
            return head.trim().split("\r\n")
        }

        private fun String.header(name: String) = if (substringBefore(':').equals(name, ignoreCase = true)) substringAfter(':').trim() else null

        /** Null when it cannot be understood, and then the whole file is the right answer. Empty when it lies behind the end. */
        internal fun rangeOf(text: String, size: Long): LongRange? {
            val (from, to) = Regex("""bytes=(\d{0,18})-(\d{0,18})""").matchEntire(text)?.destructured ?: return null
            return when {
                from.isNotEmpty() -> {
                    val last = if (to.isEmpty()) size - 1 else minOf(to.toLong(), size - 1)
                    if (to.isNotEmpty() && to.toLong() < from.toLong()) null else if (from.toLong() >= size) LongRange.EMPTY else from.toLong()..last
                }
                to.isEmpty() -> null
                to.toLong() == 0L || size == 0L -> LongRange.EMPTY
                else -> maxOf(0, size - to.toLong()) until size
            }
        }

        /** Always a download, never shown in the browser. The second name is for browsers that know RFC 5987, which is all of them. */
        internal fun attachment(name: String): Map<String, String> {
            val plain = name.map { if (it in ' '..'~' && it != '"' && it != '\\' && it != '%') it else '_' }.joinToString("")
            val full = URLEncoder.encode(name, "UTF-8").replace("+", "%20").replace("*", "%2A")
            return mapOf("Content-Disposition" to "attachment; filename=\"$plain\"; filename*=UTF-8''$full")
        }

        private inline fun quietly(act: () -> Unit) { try { act() } catch (_: IOException) { /* already gone */ } }
    }
}
