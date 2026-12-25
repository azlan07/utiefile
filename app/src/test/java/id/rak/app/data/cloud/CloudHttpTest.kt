package id.rak.app.data.cloud

import org.junit.Assert.assertFalse
import okhttp3.OkHttpClient
import okhttp3.EventListener
import okhttp3.Call
import java.util.concurrent.CopyOnWriteArrayList
import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** SECURITY §5, TESTING §2 number 15. */
class CloudHttpTest {
    private class Site(override val host: String, private val origin: () -> HttpUrl) : CloudSite {
        val keys = ArrayDeque(listOf("satu", "dua"))
        override fun origin() = origin.invoke()
        override fun credential(refused: Credential?): Credential? {
            if (refused != null && keys.size > 1) keys.removeFirst()
            return Credential("x-api-key", keys.first())
        }
    }

    private fun call(http: CloudHttp, url: String, post: Boolean = false) = runBlocking {
        http.call(Request.Builder().url(url).apply { if (post) post("isi".toRequestBody()) }.build()) { it.code to it.body.string() }
    }

    @Test
    fun `a request goes to the address of its site and carries the key`() = FakeServer { FakeResponse(200, "halo".toByteArray()) }.use { server ->
        val http = CloudHttp(listOf(Site("immich.invalid") { server.url }))
        assertEquals(200 to "halo", call(http, "https://immich.invalid/api/x?a=1"))
        val request = server.requests.single()
        assertEquals("/api/x?a=1", request.target)
        assertEquals("satu", request["x-api-key"])
        assertEquals("localhost:${server.url.port}", request["host"])
    }

    @Test
    fun `other hosts are refused before anything is sent`() = FakeServer { FakeResponse() }.use { server ->
        val http = CloudHttp(listOf(Site("immich.invalid") { server.url }))
        assertThrows(HostRefused::class.java) { call(http, "https://contoh.com/") }
        assertThrows(HostRefused::class.java) { call(http, "${server.url}api/x") } // even its own address: only the name counts
        assertEquals(0, server.requests.size)
    }

    @Test
    fun `an address that may not be used without encryption is refused at the last moment too`() {
        val http = CloudHttp(listOf(Site("immich.invalid") { "http://8.8.8.8/".toHttpUrl() }))
        assertThrows(HostRefused::class.java) { call(http, "https://immich.invalid/") }
    }

    @Test
    fun `a redirect to another host is refused and the key stays here`() = FakeServer { FakeResponse() }.use { other ->
        for (code in listOf(301, 302, 307, 308)) FakeServer { FakeResponse(code, headers = mapOf("Location" to "${other.url}curi")) }.use { server ->
            val http = CloudHttp(listOf(Site("immich.invalid") { server.url }))
            assertThrows(HostRefused::class.java) { call(http, "https://immich.invalid/api/x") }
            assertThrows(HostRefused::class.java) { runBlocking { http.probe(server.url.resolve("/api/server/ping")!!, 2_000) } }
        }
        assertEquals(0, other.requests.size)
    }

    @Test
    fun `a redirect on the same server is followed, but a body is never sent twice`() = FakeServer {
        if (it.path == "/baru") FakeResponse(200, "sampai".toByteArray()) else FakeResponse(302, headers = mapOf("Location" to "/baru"))
    }.use { server ->
        val http = CloudHttp(listOf(Site("immich.invalid") { server.url }))
        assertEquals(200 to "sampai", call(http, "https://immich.invalid/lama"))
        assertEquals(302, call(http, "https://immich.invalid/lama", post = true).first)
        Unit
    }

    @Test
    fun `an endless redirect ends`() = FakeServer { FakeResponse(302, headers = mapOf("Location" to "/lagi")) }.use { server ->
        assertThrows(IOException::class.java) { call(CloudHttp(listOf(Site("immich.invalid") { server.url })), "https://immich.invalid/lagi") }
        Unit
    }

    @Test
    fun `308 without a new address is Drive asking for more, not a redirect`() = FakeServer { FakeResponse(308, headers = mapOf("Range" to "bytes=0-9")) }.use { server ->
        assertEquals(308, call(CloudHttp(listOf(Site("www.googleapis.com") { server.url })), "https://www.googleapis.com/upload").first)
    }

    @Test
    fun `a refused key is renewed once`() = FakeServer { if (it["x-api-key"] == "dua") FakeResponse(200, "masuk".toByteArray()) else FakeResponse(401) }.use { server ->
        assertEquals(200 to "masuk", call(CloudHttp(listOf(Site("immich.invalid") { server.url })), "https://immich.invalid/"))
        assertEquals(listOf("satu", "dua"), server.requests.map { it["x-api-key"] })
    }

    @Test
    fun `a probe never carries a key`() = FakeServer { FakeResponse(200, "{}") }.use { server ->
        val http = CloudHttp(listOf(Site("immich.invalid") { server.url }))
        assertEquals("{}", runBlocking { http.probe(server.url, 2_000) })
        assertNull(server.requests.single()["x-api-key"])
        assertThrows(HostRefused::class.java) { runBlocking { http.probe("http://8.8.8.8/".toHttpUrl(), 2_000) } }
        Unit
    }

    /** Android ends an app that reads from the network on the thread that draws. It only happens when the answer comes in slowly. */
    @Test
    fun `an answer is never read on the thread that asked`() = FakeServer { FakeResponse(200, "halo".toByteArray()) }.use { server ->
        val readers = CopyOnWriteArrayList<Thread>()
        val watched = OkHttpClient.Builder().eventListener(object : EventListener() { override fun responseBodyStart(call: Call) { readers += Thread.currentThread() } })
        val http = CloudHttp(listOf(Site("immich.invalid") { server.url }), watched)
        val request = Request.Builder().url("https://immich.invalid/").build()
        runBlocking {
            http.text(request)
            http.probe(server.url, 2_000)
            http.call(request) { it.body.string() }
        }
        assertEquals(3, readers.size)
        assertFalse(Thread.currentThread() in readers)
    }
}
