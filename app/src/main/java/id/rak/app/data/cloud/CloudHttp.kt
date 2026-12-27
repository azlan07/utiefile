package id.rak.app.data.cloud

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** The value never gets into a log by accident. */
class Credential(val header: String, val value: String) {
    override fun toString() = header
}

/** A service that the owner has connected. */
interface CloudSite {
    /** Requests name the site by this host. Where it really is can change with the network, and only [CloudHttp] needs to know. */
    val host: String

    /** May block. Throws an [IOException] when the site cannot be reached. */
    fun origin(): HttpUrl

    /** May block. [refused] is what the server has just turned down. Null to give up. */
    fun credential(refused: Credential? = null): Credential?

    /** Nobody answered at [origin]. Where to try instead, or null. May block, and throws like [origin]. */
    fun lost(origin: HttpUrl): HttpUrl? = null
}

/** A request to a place that nobody has connected. */
class HostRefused : IOException("This host is not connected")

/** The server has answered, but not with what was asked for. [reason] is its own short word for it, if it has one. */
class HttpFailure(val code: Int, val body: String) : IOException("HTTP $code") {
    val reason = Regex("\"reason\"\\s*:\\s*\"(\\w+)\"").find(body)?.groupValues?.get(1)

    /** Trouble that may be over in a moment. */
    val isPassing get() = code == 408 || code == 429 || code >= 500 || code == 403 && reason?.endsWith("ateLimitExceeded") == true
}

/** The server has said something that utiefile does not understand. */
class BadAnswer(cause: Exception) : IOException("Not understood", cause)

val cloudJson = Json { ignoreUnknownKeys = true }

/** Never throws anything but an [IOException]. A long text takes a while: not on the thread that draws. */
inline fun <reified T> parse(text: String): T = try {
    cloudJson.decodeFromString<T>(text)
} catch (error: SerializationException) {
    throw BadAnswer(error)
} catch (error: IllegalArgumentException) {
    throw BadAnswer(error)
}

/** The only way out of the phone (SECURITY §5): no other hosts, no key for strangers. */
class CloudHttp(private val sites: List<CloudSite>, builder: OkHttpClient.Builder = OkHttpClient.Builder()) {
    private val plain = builder.followRedirects(false).followSslRedirects(false)
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).writeTimeout(30, TimeUnit.SECONDS).build()

    /** For the image loader and the player, which make their own calls. */
    val client = plain.newBuilder().addInterceptor(::pass).build()

    /** The answer is read by [read] away from the thread that asks, and closed after it. */
    suspend fun <T> call(request: Request, read: suspend (Response) -> T): T = withContext(Dispatchers.IO) { client.newCall(request).await().use { read(it) } }

    /** Asks an address that is not trusted yet. Without any key, and the answer is cut off after a few words. */
    suspend fun probe(url: HttpUrl, timeoutMillis: Long): String = withContext(Dispatchers.IO) {
        if (!UrlPolicy.isAllowed(url)) throw HostRefused()
        val quick = plain.newBuilder().callTimeout(timeoutMillis, TimeUnit.MILLISECONDS).build()
        quick.newCall(Request.Builder().url(url).build()).await().use { response ->
            if (response.isRedirect) throw HostRefused()
            if (!response.isSuccessful) throw HttpFailure(response.code, "")
            response.peekBody(1_000).string()
        }
    }

    private fun pass(chain: Interceptor.Chain): Response {
        val site = sites.firstOrNull { it.host == chain.request().url.host } ?: throw HostRefused()
        val origin = site.origin()
        return try {
            travel(chain, site, origin)
        } catch (error: HostRefused) {
            throw error
        } catch (error: IOException) {
            if (chain.call().isCanceled()) throw error
            val other = site.lost(origin)
            // What had a body may have arrived. Whoever sent it knows how to find out.
            if (other == null || other == origin || chain.request().body != null) throw error
            travel(chain, site, other)
        }
    }

    private fun travel(chain: Interceptor.Chain, site: CloudSite, origin: HttpUrl): Response {
        if (!UrlPolicy.isAllowed(origin)) throw HostRefused()
        var request = chain.request().newBuilder().url(chain.request().url.at(origin)).build()
        repeat(MAX_HOPS) {
            val response = chain.withKey(request, site)
            val location = response.header("Location")
            if (response.code !in 300..399 || location == null) return response
            val next = request.url.resolve(location)
            if (next != null && next.isAt(origin) && request.body != null) return response // nothing is sent twice unasked
            response.close()
            if (next == null || !next.isAt(origin)) throw HostRefused()
            request = request.newBuilder().url(next).build()
        }
        throw IOException("Too many redirects")
    }

    private fun Interceptor.Chain.withKey(request: Request, site: CloudSite): Response {
        fun send(key: Credential?) = proceed(if (key == null) request else request.newBuilder().header(key.header, key.value).build())
        val key = site.credential()
        val response = send(key)
        if (response.code != 401 || key == null) return response
        val fresh = site.credential(refused = key)
        if (fresh == null || fresh.value == key.value) return response
        response.close()
        return send(fresh)
    }

    /** Reads the answer, or explains a refusal. */
    suspend fun text(request: Request): String = call(request) { response ->
        val body = response.body.string()
        if (response.isSuccessful) body else throw HttpFailure(response.code, body)
    }

    private companion object {
        const val MAX_HOPS = 5
    }
}

private fun HttpUrl.at(origin: HttpUrl) = newBuilder().scheme(origin.scheme).host(origin.host).port(origin.port).build()

private fun HttpUrl.isAt(origin: HttpUrl) = scheme == origin.scheme && host == origin.host && port == origin.port

@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun Call.await(): Response = suspendCancellableCoroutine { waiting ->
    waiting.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = waiting.resumeWith(Result.failure(e))
        override fun onResponse(call: Call, response: Response) = waiting.resume(response) { _, late, _ -> late.close() }
    })
}
