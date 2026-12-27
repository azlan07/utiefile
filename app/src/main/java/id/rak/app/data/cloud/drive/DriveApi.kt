package id.rak.app.data.cloud.drive

import id.rak.app.data.cloud.CloudHttp
import id.rak.app.data.cloud.FileBody
import id.rak.app.data.cloud.HttpFailure
import id.rak.app.data.cloud.download
import id.rak.app.data.cloud.parse
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.format.DateTimeParseException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

const val DRIVE_HOST = "www.googleapis.com"

const val FOLDER_TYPE = "application/vnd.google-apps.folder"
private const val SHORTCUT_TYPE = "application/vnd.google-apps.shortcut"
private const val PDF = "application/pdf"
private const val FIELDS = "id,name,mimeType,size,modifiedTime,parents,shortcutDetails(targetId,targetMimeType)"

@Serializable
data class DriveFile(
    val id: String, val name: String, val mimeType: String, val size: String? = null, val modifiedTime: String? = null, val parents: List<String> = emptyList(),
    val shortcutDetails: Shortcut? = null,
) {
    @Serializable
    data class Shortcut(val targetId: String, val targetMimeType: String)

    val modifiedAt: Long get() = try { modifiedTime?.let { Instant.parse(it).toEpochMilli() } ?: 0 } catch (_: DateTimeParseException) { 0 }
    /** A shortcut counts as what it leads to. */
    val realType: String get() = shortcutDetails?.targetMimeType?.takeIf { mimeType == SHORTCUT_TYPE } ?: mimeType
}

/** Docs, Sheets and Slides exist only at Google. They leave it as PDF. */
fun isGoogleDocument(mimeType: String) = mimeType.startsWith("application/vnd.google-apps.") && mimeType != FOLDER_TYPE

/** The few calls of Drive REST v3 that utiefile needs. */
class DriveApi(private val http: CloudHttp) {
    @Serializable private class Page(val nextPageToken: String? = null, val files: List<DriveFile> = emptyList())
    @Serializable private class About(val user: User)
    @Serializable private class User(val emailAddress: String)

    suspend fun account(): String = parse<About>(get(url("about") { addQueryParameter("fields", "user(emailAddress)") })).user.emailAddress

    /** Page by page, so that a long folder shows its beginning early. */
    suspend fun list(folder: String, onPage: suspend (List<DriveFile>) -> Unit) = pages("'${folder.quoted()}' in parents and trashed = false", "folder,name_natural", onPage)

    /** One page is enough: whoever finds more than this has to type more. */
    suspend fun search(text: String): List<DriveFile> = page("name contains '${text.quoted()}' and trashed = false", "folder,modifiedTime desc", 100, null).files

    private suspend fun pages(query: String, order: String, onPage: suspend (List<DriveFile>) -> Unit) {
        var token: String? = null
        do {
            val page = page(query, order, 1_000, token)
            onPage(page.files)
            token = page.nextPageToken
        } while (token != null)
    }

    private suspend fun page(query: String, order: String, size: Int, token: String?): Page = withContext(Dispatchers.Default) {
        val text = get(
            url("files") {
                addQueryParameter("q", query)
                addQueryParameter("orderBy", order)
                addQueryParameter("pageSize", "$size")
                addQueryParameter("fields", "nextPageToken,files($FIELDS)")
                if (token != null) addQueryParameter("pageToken", token)
            },
        )
        parse(text)
    }

    suspend fun createFolder(parent: String, name: String): DriveFile {
        val body = buildJsonObject { put("name", name); put("mimeType", FOLDER_TYPE); putJsonArray("parents") { add(parent) } }
        return change(Request.Builder().url(url("files") { addQueryParameter("fields", FIELDS) }).post(body.toString().asJson()))
    }

    suspend fun rename(id: String, name: String): DriveFile = patch(id, buildJsonObject { put("name", name) }.toString())

    /** In or out of Drive's own bin, where things stay for 30 days. */
    suspend fun setTrashed(id: String, trashed: Boolean) { patch(id, buildJsonObject { put("trashed", trashed) }.toString()) }

    private suspend fun patch(id: String, body: String): DriveFile = change(Request.Builder().url(url("files/$id") { addQueryParameter("fields", FIELDS) }).patch(body.asJson()))

    private suspend fun change(request: Request.Builder): DriveFile = parse(http.text(request.build()))

    fun mediaUrl(id: String): String = url("files/$id") { addQueryParameter("alt", "media") }.toString()

    suspend fun download(id: String, mimeType: String, part: File, onBytes: (Long) -> Unit) = http.download(
        if (isGoogleDocument(mimeType)) url("files/$id/export") { addQueryParameter("mimeType", PDF) }.toString() else mediaUrl(id), part, onBytes,
    )

    /** Asks for an address that remembers how much of the file has arrived. [replaces] is an existing file that gets new content. */
    suspend fun startUpload(file: File, name: String, parent: String, mimeType: String, replaces: String?): String {
        val url = "https://$DRIVE_HOST/upload/drive/v3/files${replaces?.let { "/$it" }.orEmpty()}?uploadType=resumable&fields=$FIELDS"
        val about = buildJsonObject {
            put("modifiedTime", Instant.ofEpochMilli(file.lastModified()).toString())
            if (replaces == null) { put("name", name); putJsonArray("parents") { add(parent) } }
        }.toString().asJson()
        val request = Request.Builder().url(url).header("X-Upload-Content-Type", mimeType).header("X-Upload-Content-Length", "${file.length()}")
        return http.call((if (replaces == null) request.post(about) else request.patch(about)).build()) { response ->
            if (!response.isSuccessful) throw HttpFailure(response.code, response.body.string())
            response.header("Location") ?: throw IOException("No address to upload to")
        }
    }

    private sealed interface Progress {
        class Arrived(val file: DriveFile) : Progress
        class Until(val offset: Long) : Progress
        data object Forgotten : Progress
    }

    private suspend fun progress(address: String, size: Long): Progress =
        http.call(Request.Builder().url(address).header("Content-Range", "bytes */$size").put(NOTHING).build()) { response ->
            when {
                response.code == 308 -> Progress.Until(response.header("Range")?.substringAfterLast('-')?.toLongOrNull()?.plus(1) ?: 0)
                response.isSuccessful -> Progress.Arrived(parse(response.body.string()))
                response.code == 404 || response.code == 410 -> Progress.Forgotten
                else -> throw HttpFailure(response.code, response.body.string())
            }
        }

    /** Sends the rest of [file]. Null when Drive no longer knows [address] and a new one is needed. */
    suspend fun upload(address: String, file: File, mimeType: String, fresh: Boolean, onBytes: (Long) -> Unit): DriveFile? {
        val size = file.length()
        var offset = 0L
        if (!fresh) {
            when (val progress = progress(address, size)) {
                is Progress.Arrived -> return progress.file
                is Progress.Until -> offset = progress.offset
                Progress.Forgotten -> return null
            }
            onBytes(offset)
        }
        val request = Request.Builder().url(address).put(FileBody(file, offset, mimeType, onBytes))
        if (offset > 0) request.header("Content-Range", "bytes $offset-${size - 1}/$size")
        return http.call(request.build()) { response ->
            when {
                response.isSuccessful -> parse(response.body.string())
                response.code == 404 || response.code == 410 -> null
                response.code == 308 -> throw IOException("Drive has not got everything")
                else -> throw HttpFailure(response.code, response.body.string())
            }
        }
    }

    private suspend fun get(url: HttpUrl) = http.text(Request.Builder().url(url).build())

    private fun url(path: String, query: HttpUrl.Builder.() -> Unit): HttpUrl = "https://$DRIVE_HOST/drive/v3/$path".toHttpUrl().newBuilder().apply(query).build()

    private fun String.asJson() = toRequestBody("application/json; charset=UTF-8".toMediaType())

    private fun String.quoted() = replace("\\", "\\\\").replace("'", "\\'")

    private companion object {
        val NOTHING: RequestBody = ByteArray(0).toRequestBody()
    }
}
