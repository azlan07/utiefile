package id.rak.app.data.cloud.drive

import android.content.Intent
import id.rak.app.data.cloud.FakeRequest
import id.rak.app.data.cloud.FakeResponse
import id.rak.app.data.cloud.FakeServer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class FakeGoogle : GoogleAccess {
    var grant: () -> Grant = { Grant.Token("t1") }
    val forgotten = mutableListOf<String>()
    var revoked: String? = null
    override suspend fun authorize() = grant()
    override fun resultOf(data: Intent?) = grant()
    override suspend fun forget(token: String) { forgotten += token }
    override suspend fun revoke(account: String): Boolean { revoked = account; return true }
}

/** The part of Drive REST v3 that utiefile uses, as its discovery document describes it. */
class FakeDrive : AutoCloseable {
    class Item(val id: String, var name: String, val parent: String, val type: String, var content: ByteArray = ByteArray(0), var trashed: Boolean = false, val target: Pair<String, String>? = null)
    private class Session(val item: Item, val size: Int, var got: ByteArray = ByteArray(0), val isNew: Boolean)

    val items = LinkedHashMap<String, Item>()
    var token = "t1"
    var pageSize = 1_000
    /** Fails the next requests with this. */
    val failures = ArrayDeque<FakeResponse>()
    /** Sends only this much of the next file, then hangs up. */
    var cutDownloadAfter: Int? = null
    private val sessions = LinkedHashMap<String, Session>()
    private var ids = 0
    val server = FakeServer(::answer).apply { partial = { request -> sessions[request.query["upload_id"]]?.let { it.got += request.body } } }

    fun add(name: String, parent: String = DRIVE_ROOT, content: String = "", type: String = "text/plain", target: Pair<String, String>? = null) =
        Item("i${++ids}", name, parent, type, content.toByteArray(), target = target).also { items[it.id] = it }

    fun folder(name: String, parent: String = DRIVE_ROOT) = add(name, parent, type = FOLDER_TYPE)
    fun named(name: String) = items.values.filter { it.name == name && !it.trashed }
    fun forgetSessions() = sessions.clear()
    val sent get() = server.requests.filter { it.method == "PUT" }

    private fun answer(request: FakeRequest): FakeResponse {
        if (request["authorization"] != "Bearer $token") return FakeResponse(401, "{}")
        failures.removeFirstOrNull()?.let { return it }
        val id = request.path.substringAfter("files/", "").substringBefore('/')
        return when {
            request.path == "/drive/v3/about" -> FakeResponse(200, """{"user":{"emailAddress":"a@b.c"}}""")
            request.path.startsWith("/upload/") -> upload(request, id)
            request.path == "/drive/v3/files" && request.method == "GET" -> list(request)
            request.path == "/drive/v3/files" -> {
                val body = Json.parseToJsonElement(request.text).jsonObject
                FakeResponse(200, json(add(body.text("name"), body.getValue("parents").jsonArray[0].jsonPrimitive.content, type = body.text("mimeType"))))
            }
            request.method == "PATCH" -> {
                val body = Json.parseToJsonElement(request.text).jsonObject
                val item = items[id] ?: return FakeResponse(404, "{}")
                if ("name" in body) item.name = body.text("name")
                if ("trashed" in body) item.trashed = body.text("trashed").toBoolean()
                FakeResponse(200, json(item))
            }
            request.path.endsWith("/export") -> FakeResponse(200, "PDF ${items.getValue(id).name}".toByteArray())
            request.query["alt"] == "media" -> media(request, items[id] ?: return FakeResponse(404, "{}"))
            else -> FakeResponse(400, "{}")
        }
    }

    private fun kotlinx.serialization.json.JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private fun list(request: FakeRequest): FakeResponse {
        val query = request.query.getValue("q")
        val word = Regex("name contains '(.*)' and trashed = false").matchEntire(query)?.groupValues?.get(1)?.replace("\\'", "'")
        val parent = Regex("'(.*)' in parents and trashed = false").matchEntire(query)?.groupValues?.get(1)
        val found = items.values.filter { !it.trashed && if (word != null) word.lowercase() in it.name.lowercase() else it.parent == parent }
        val from = request.query["pageToken"]?.toInt() ?: 0
        val next = (from + pageSize).takeIf { it < found.size }
        return FakeResponse(200, """{${next?.let { """"nextPageToken":"$it",""" }.orEmpty()}"files":[${found.drop(from).take(pageSize).joinToString(",", transform = ::json)}]}""")
    }

    private fun media(request: FakeRequest, item: Item): FakeResponse {
        val from = request["range"]?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
        if (from >= item.content.size && from > 0) return FakeResponse(416, ByteArray(0), mapOf("Content-Range" to "bytes */${item.content.size}"))
        val cut = cutDownloadAfter.also { cutDownloadAfter = null }
        return FakeResponse(if (from > 0) 206 else 200, item.content.drop(from).toByteArray(), cutAfter = cut)
    }

    private fun upload(request: FakeRequest, id: String): FakeResponse {
        val key = request.query["upload_id"]
        if (key == null) {
            val body = Json.parseToJsonElement(request.text).jsonObject
            val size = request["x-upload-content-length"]!!.toInt()
            val type = request["x-upload-content-type"]!!
            val session = if (request.method == "PATCH") Session(items.getValue(id), size, isNew = false)
            else Session(Item("i${++ids}", body.text("name"), body.getValue("parents").jsonArray[0].jsonPrimitive.content, type), size, isNew = true)
            sessions["u${sessions.size}"] = session
            return FakeResponse(200, ByteArray(0), mapOf("Location" to "https://$DRIVE_HOST/upload/drive/v3/files?uploadType=resumable&upload_id=u${sessions.size - 1}"))
        }
        val session = sessions[key] ?: return FakeResponse(404, "{}")
        val range = request["content-range"]
        if (range?.startsWith("bytes */") != true) {
            val from = range?.removePrefix("bytes ")?.substringBefore('-')?.toInt() ?: 0
            if (from != session.got.size) return FakeResponse(400, "{}")
            session.got += request.body
        }
        if (session.got.size < session.size) return FakeResponse(308, ByteArray(0), if (session.got.isEmpty()) emptyMap() else mapOf("Range" to "bytes=0-${session.got.size - 1}"))
        session.item.content = session.got
        items[session.item.id] = session.item
        return FakeResponse(200, json(session.item))
    }

    private fun json(item: Item): String {
        val shortcut = item.target?.let { (id, type) -> ""","shortcutDetails":{"targetId":"$id","targetMimeType":"$type"}""" }.orEmpty()
        val size = if (item.type.startsWith("application/vnd.google-apps.")) "" else ""","size":"${item.content.size}""""
        return """{"id":"${item.id}","name":${Json.encodeToString(item.name)},"mimeType":"${item.type}","modifiedTime":"2026-05-01T10:00:00.000Z","parents":["${item.parent}"]$size$shortcut}"""
    }

    override fun close() = server.close()
}
