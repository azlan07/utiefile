package id.rak.app.data.cloud.immich

import id.rak.app.data.cloud.FakeRequest
import id.rak.app.data.cloud.FakeResponse
import id.rak.app.data.cloud.FakeServer
import id.rak.app.data.cloud.NetworkMonitor
import id.rak.app.data.cloud.NetworkState
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class FakeNetworks(state: NetworkState = NetworkState(online = true, wifi = true)) : NetworkMonitor {
    override val state = MutableStateFlow(state)
    fun become(online: Boolean = true, wifi: Boolean = true, vpn: Boolean = false) { state.value = NetworkState(online, wifi, vpn, state.value.change + 1) }
}

class FakeTailscale(override var isInstalled: Boolean = true, private val onConnect: () -> Unit = {}) : Tailscale {
    var asked = 0
    override fun connect() { asked++; onConnect() }
}

/** An Immich of version 2 or 4, with the differences that matter to utiefile (their OpenAPI descriptions, 2.7.5 and 4.0.1). */
class FakeImmich(private val major: Int = 4) : AutoCloseable {
    class Asset(val id: String, val name: String, val content: ByteArray, val month: String)

    val assets = mutableListOf<Asset>()
    val inAlbum = mutableListOf<Pair<String, String>>()
    var key = "kunci"
    /** What this key may not do. */
    var missing: String? = null
    val server = FakeServer(::answer)
    val uploads get() = server.requests.filter { it.method == "POST" && it.path == "/api/assets" }

    fun add(name: String, content: String = name, month: String = "2026-05-01") = Asset("id-${assets.size}", name, content.toByteArray(), month).also { assets += it }

    private fun answer(request: FakeRequest): FakeResponse {
        val path = request.path.removePrefix("/api/")
        if (path == "server/ping") return FakeResponse(200, """{"res":"pong"}""")
        if (path == "server/version") return FakeResponse(200, if (major > 2) """{"major":$major,"minor":0,"patch":1,"prerelease":null,"featureLevel":3}""" else """{"major":$major,"minor":7,"patch":5}""")
        if (request["x-api-key"] != key) return FakeResponse(401, """{"message":"Invalid API key","error":"Unauthorized","statusCode":401}""")
        fun needs(permission: String) = if (missing == permission) FakeResponse(403, """{"message":"Missing required permission: $permission","statusCode":403}""") else null
        val id = path.substringAfter("assets/", "").substringBefore('/')
        return when {
            path == "users/me" -> needs("user.read") ?: FakeResponse(200, "{}")
            path == "timeline/buckets" -> needs("asset.read") ?: FakeResponse(200, assets.groupBy { it.month }.entries.joinToString(",", "[", "]") { """{"timeBucket":"${it.key}","count":${it.value.size}}""" })
            path == "timeline/bucket" -> assets.filter { it.month == request.query["timeBucket"] }.let { all ->
                fun column(value: (Asset) -> String) = all.joinToString(",", "[", "]", transform = value)
                val duration = column { if (!it.name.endsWith("mp4")) "null" else if (major > 2) "62500" else "\"0:01:02.500\"" }
                FakeResponse(200, """{"id":${column { "\"${it.id}\"" }},"isImage":${column { "${!it.name.endsWith("mp4")}" }},"fileCreatedAt":${column { "\"2026-05-03T04:05:06.000Z\"" }},"duration":$duration}""")
            }
            path == "albums" -> needs("album.read") ?: FakeResponse(200, """[{"id":"a1","albumName":"Keluarga","assetCount":3,"albumThumbnailAssetId":null,"description":""}]""")
            path == "assets/bulk-upload-check" -> {
                val checksum = Json.parseToJsonElement(request.text).jsonObject.getValue("assets").jsonArray[0].jsonObject.getValue("checksum").jsonPrimitive.content
                val known = assets.firstOrNull { sha1(it.content) == checksum }
                FakeResponse(200, if (known == null) """{"results":[{"id":"1","action":"accept"}]}""" else """{"results":[{"id":"1","action":"reject","reason":"duplicate","assetId":"${known.id}","isTrashed":false}]}""")
            }
            path == "assets" -> needs("asset.upload") ?: upload(request)
            path.startsWith("albums/") -> {
                val asset = Json.parseToJsonElement(request.text).jsonObject.getValue("ids").jsonArray[0].jsonPrimitive.content
                needs("albumAsset.create") ?: if (path == "albums/a1/assets") { inAlbum += "a1" to asset; FakeResponse(200, "[]") } else FakeResponse(400, """{"message":"Not found or no albumAsset.create access"}""")
            }
            path.endsWith("/original") -> needs("asset.download") ?: FakeResponse(200, assets.first { it.id == id }.content)
            path.startsWith("assets/") -> assets.first { it.id == id }.let { FakeResponse(200, """{"originalFileName":"${it.name}","fileCreatedAt":"2026-05-03T04:05:06.000Z","exifInfo":{"fileSizeInByte":${it.content.size}}}""") }
            else -> FakeResponse(404, "{}")
        }
    }

    /** Version 4 checks strictly and refuses fields it does not know. */
    private fun upload(request: FakeRequest): FakeResponse {
        val text = request.body.toString(Charsets.ISO_8859_1)
        val fields = Regex("name=\"(\\w+)\"").findAll(text).map { it.groupValues[1] }.toSet()
        val wanted = setOf("assetData", "fileCreatedAt", "fileModifiedAt") + if (major < 3) setOf("deviceAssetId", "deviceId") else emptySet()
        if (fields != wanted) return FakeResponse(400, """{"message":"$fields"}""")
        val name = Regex("filename=\"([^\"]+)\"").find(text)!!.groupValues[1]
        val content = text.substringAfter("filename=\"$name\"").substringAfter("\r\n\r\n").substringBeforeLast("\r\n--").toByteArray(Charsets.ISO_8859_1)
        if (request["x-immich-checksum"] != sha1(content)) return FakeResponse(400, "{}")
        return FakeResponse(201, """{"id":"${Asset("id-${assets.size}", name, content, "2026-05-01").also { assets += it }.id}","status":"created"}""")
    }

    private fun sha1(content: ByteArray) = MessageDigest.getInstance("SHA-1").digest(content).joinToString("") { "%02x".format(it) }

    override fun close() = server.close()
}
