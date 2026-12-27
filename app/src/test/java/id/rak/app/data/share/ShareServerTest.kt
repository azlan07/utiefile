package id.rak.app.data.share

import id.rak.app.data.files.FileEntry
import java.io.ByteArrayInputStream
import java.io.File
import java.net.InetAddress
import java.net.Socket
import java.nio.file.Files
import java.util.zip.ZipInputStream
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ShareServerTest {
    @get:Rule val folder = TemporaryFolder()
    private val song = ByteArray(300_000) { (it * 7).toByte() }
    private lateinit var server: ShareServer
    private var addresses = listOf(InetAddress.getByName("127.0.0.1"))

    private class Answer(val status: Int, val headers: Map<String, String>, val body: ByteArray)

    private fun entry(file: File) = FileEntry(file.path, file.name, file.isDirectory, if (file.isDirectory) 0 else file.length(), file.lastModified())
    private fun file(path: String, bytes: ByteArray) = folder.root.resolve(path).also { it.parentFile!!.mkdirs(); it.writeBytes(bytes) }

    @Before
    fun open() {
        file("rahasia.txt", "tidak dikirim".toByteArray())
        file("Album/01.mp3", song)
        file("Album/Lirik/01.lrc", "[00:01]la".toByteArray())
        Files.createSymbolicLink(folder.root.resolve("Album/jalan pintas.txt").toPath(), folder.root.resolve("rahasia.txt").toPath())
        val items = ShareItem.of(listOf(entry(file("Lagu \"baru\" é.mp3", song)), entry(folder.root.resolve("Album")), entry(file("kosong.txt", ByteArray(0)))))
        server = ShareServer(items, { all -> all.joinToString { it.name } }, { addresses })
    }

    @After fun close() = server.close()

    private fun raw(request: String): Answer? = Socket("127.0.0.1", server.port).use { line ->
        line.soTimeout = 5_000
        line.getOutputStream().write(request.toByteArray())
        val all = try { line.getInputStream().readBytes() } catch (_: java.net.SocketException) { return null }
        val head = String(all, Charsets.ISO_8859_1).substringBefore("\r\n\r\n")
        if (head.isEmpty()) return null
        val lines = head.split("\r\n")
        Answer(lines[0].split(' ')[1].toInt(), lines.drop(1).associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }, all.copyOfRange(head.length + 4, all.size))
    }

    private fun get(path: String, vararg headers: String, method: String = "GET") = raw("$method $path HTTP/1.1\r\nHost: x\r\n${headers.joinToString("") { "$it\r\n" }}\r\n")!!
    private val code get() = server.code

    @Test
    fun `the page and the files arrive whole`() {
        val page = get("/$code/")
        assertEquals(200, page.status)
        assertTrue(page.headers.getValue("content-security-policy").startsWith("default-src 'none'"))
        val file = get("/$code/f/0")
        assertArrayEquals(song, file.body)
        assertEquals("attachment; filename=\"Lagu _baru_ _.mp3\"; filename*=UTF-8''Lagu%20%22baru%22%20%C3%A9.mp3", file.headers["content-disposition"])
        assertEquals("300000", file.headers["content-length"])
        assertEquals(0, get("/$code/f/2").body.size)
        assertEquals("the address without its last slash", "/$code/", get("/$code").headers["location"])
        val end = System.nanoTime() + 2_000_000_000
        while (server.traffic.value.finished < 2 && System.nanoTime() < end) Thread.sleep(5)
        assertEquals(ShareTraffic(0, 2, 300_000), server.traffic.value)
    }

    @Test // AC-22-1
    fun `without the code there is nothing`() {
        for (path in listOf("/", "/f/0", "/${code.dropLast(1)}/", "/${code}x/f/0", "//$code/f/0", "/favicon.ico", "/${code.uppercase()}/")) {
            val answer = get(path)
            assertEquals(path, 404, answer.status)
            assertEquals(path, 0, answer.body.size)
        }
    }

    @Test // AC-22-2
    fun `nothing but the chosen files can be asked for`() {
        for (path in listOf("f/3", "f/-1", "f/1", "z/0", "f/../rahasia.txt", "f/rahasia.txt", "f/0/../../rahasia.txt", "f/%2e%2e%2frahasia.txt", "z/1/01.mp3", "f/99999999999", "all/x")) assertEquals(path, 404, get("/$code/$path").status)
        assertEquals(405, get("/$code/f/0", method = "DELETE").status)
        assertEquals(405, get("/$code/f/0", method = "POST").status)
    }

    @Test // AC-22-3
    fun `a broken download goes on where it stopped`() {
        val rest = get("/$code/f/0", "Range: bytes=200000-")
        assertEquals(206, rest.status)
        assertEquals("bytes 200000-299999/300000", rest.headers["content-range"])
        assertArrayEquals(song.copyOfRange(200_000, 300_000), rest.body)
        assertArrayEquals(song.copyOfRange(5, 10), get("/$code/f/0", "range: bytes=5-9").body)
        assertArrayEquals(song.copyOfRange(299_990, 300_000), get("/$code/f/0", "Range: bytes=-10").body)
        assertEquals(416, get("/$code/f/0", "Range: bytes=300000-").status)
        assertEquals("nonsense gets everything", 200, get("/$code/f/0", "Range: bytes=9-5").status)
        val head = get("/$code/f/0", method = "HEAD")
        assertEquals("300000", head.headers["content-length"])
        assertEquals(0, head.body.size)
    }

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> = ZipInputStream(ByteArrayInputStream(bytes)).use { zip -> generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes() } }

    @Test
    fun `folders come as ZIP, without what links point to`() {
        val album = unzip(get("/$code/z/1").body)
        assertEquals(setOf("Album/", "Album/01.mp3", "Album/Lirik/", "Album/Lirik/01.lrc"), album.keys)
        assertArrayEquals(song, album["Album/01.mp3"])
        val all = unzip(get("/$code/all").body)
        assertEquals(setOf("Lagu \"baru\" é.mp3", "Album/", "Album/01.mp3", "Album/Lirik/", "Album/Lirik/01.lrc", "kosong.txt"), all.keys)
    }

    @Test
    fun `files with the same name stay apart`() {
        val same = listOf(FileEntry("/a/x.jpg", "x.jpg", false, 1, 0), FileEntry("/b/X.jpg", "X.jpg", false, 1, 0), FileEntry("/c/x (2).jpg", "x (2).jpg", false, 1, 0), FileEntry("/d/x", "x", true, 0, 0))
        assertEquals(listOf("x.jpg", "X (2).jpg", "x (2) (2).jpg", "x"), ShareItem.of(same).map { it.name })
    }

    @Test // AC-22-5
    fun `closing cuts every line`() {
        val big = file("besar.bin", ByteArray(20_000_000))
        val server = ShareServer(ShareItem.of(listOf(entry(big))), { "" }, { addresses })
        Socket("127.0.0.1", server.port).use { line ->
            line.soTimeout = 5_000
            line.getOutputStream().write("GET /${server.code}/f/0 HTTP/1.1\r\n\r\n".toByteArray())
            line.getInputStream().readNBytes(1_000)
            server.close()
            val rest = try { line.getInputStream().readBytes().size } catch (_: java.net.SocketException) { 0 }
            assertTrue("$rest", rest < 20_000_000 - 1_000)
        }
        // The kernel may take one more caller while the port closes, but nobody is answered.
        val end = System.nanoTime() + 2_000_000_000
        var refused = false
        while (!refused && System.nanoTime() < end) {
            try {
                Socket("127.0.0.1", server.port).use { line ->
                    line.soTimeout = 500
                    line.getOutputStream().write("GET /${server.code}/ HTTP/1.1\r\n\r\n".toByteArray())
                    assertEquals(-1, line.getInputStream().read())
                }
            } catch (_: java.net.ConnectException) { refused = true } catch (_: java.net.SocketException) { /* cut off */ }
        }
        assertTrue(refused)
    }

    @Test // TECH-SPEC §6b
    fun `whoever comes over another way than Wi-Fi is turned away`() {
        addresses = listOf(InetAddress.getByName("192.168.1.5"))
        assertNull(raw("GET /$code/ HTTP/1.1\r\n\r\n"))
    }

    @Test
    fun `odd requests do no harm`() {
        assertNull("too long", raw("GET /$code/ HTTP/1.1\r\nX: ${"a".repeat(9_000)}\r\n\r\n"))
        assertNull("not a request", raw("halo\r\n\r\n"))
        assertEquals(200, get("/$code/").status)
    }

    @Test
    fun `a file that is gone says so`() {
        folder.root.resolve("kosong.txt").delete()
        assertEquals(410, get("/$code/f/2").status)
    }

    @Test
    fun `names cannot smuggle code into the page or the headers`() {
        assertEquals("&lt;img src=x onerror=&quot;a&#39;&quot;&gt;&amp;", SharePage.escaped("<img src=x onerror=\"a'\">&"))
        assertFalse(ShareServer.attachment("a\r\nSet-Cookie: x\".txt").values.single().contains('\n'))
        assertTrue(ShareServer.newCode() != ShareServer.newCode())
        assertTrue(listOf("wlan0", "ap0", "swlan0", "eth0", "softap0").all(PhoneAddresses::isLocal))
        assertFalse(listOf("rmnet_data0", "tun0", "ccmni1", "clat4").any(PhoneAddresses::isLocal))
    }
}
