package id.rak.app.data.cloud.immich

import id.rak.app.data.cloud.CloudHttp
import id.rak.app.data.cloud.FileBody
import id.rak.app.data.cloud.HttpFailure
import id.rak.app.data.cloud.download
import id.rak.app.data.cloud.parse
import java.io.File
import java.time.Instant
import java.time.format.DateTimeParseException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** A month of the timeline. [key] is what the server calls it, "2026-05-01". */
@Serializable
data class TimeBucket(val timeBucket: String, val count: Int)

/** A photo or a video. */
data class Shot(val id: String, val isVideo: Boolean, val takenAt: Long, val seconds: Int?)

@Serializable
data class ImmichAlbum(val id: String, val albumName: String, val assetCount: Int, val albumThumbnailAssetId: String? = null)

/** What a download needs to know. */
class Original(val name: String, val size: Long, val modifiedAt: Long)

/** The calls of Immich that utiefile needs, compared for the servers 2.7.5 and 4.0.1. */
class ImmichApi(private val http: CloudHttp) {
    @Serializable private class Columns(val id: List<String>, val isImage: List<Boolean>, val fileCreatedAt: List<String>, val duration: List<JsonPrimitive?> = emptyList())
    @Serializable private class Asset(val originalFileName: String, val fileCreatedAt: String, val exifInfo: Exif? = null)
    @Serializable private class Exif(val fileSizeInByte: Long? = null)
    @Serializable private class Checks(val results: List<Check>)
    @Serializable private class Check(val action: String, val assetId: String? = null)
    @Serializable class Uploaded(val id: String, private val status: String) { val isNew get() = status == "created" }

    /** Whether the server lets this key in, and how old it is. */
    suspend fun check(): ImmichVersion {
        val version = parse<ImmichVersion>(get("server/version", ""))
        get("users/me", "user.read")
        return version
    }

    suspend fun months(album: String?): List<TimeBucket> = parse(get("timeline/buckets", "asset.read") { which(album) })

    /** A month can hold thousands. */
    suspend fun shots(month: String, album: String?): List<Shot> = withContext(Dispatchers.Default) {
        val columns = parse<Columns>(get("timeline/bucket", "asset.read") { which(album); addQueryParameter("timeBucket", month) })
        columns.id.indices.map { i ->
            Shot(columns.id[i], !columns.isImage[i], instant(columns.fileCreatedAt[i]), seconds(columns.duration.getOrNull(i)))
        }
    }

    /** An album is shown whole, the timeline without what the owner has archived. */
    private fun HttpUrl.Builder.which(album: String?) { if (album != null) addQueryParameter("albumId", album) else addQueryParameter("visibility", "timeline") }

    suspend fun albums(): List<ImmichAlbum> = parse(get("albums", "album.read"))

    suspend fun original(id: String): Original = parse<Asset>(get("assets/$id", "asset.read")).let { Original(it.originalFileName, it.exifInfo?.fileSizeInByte ?: 0, instant(it.fileCreatedAt)) }

    suspend fun download(id: String, part: File, onBytes: (Long) -> Unit) = explain("asset.download") { http.download(url("assets/$id/original").toString(), part, onBytes) }

    /** The id of a file that the server has already, by its content. */
    suspend fun find(checksum: String): String? {
        val body = buildJsonObject { putJsonArray("assets") { addJsonObject { put("id", "1"); put("checksum", checksum) } } }
        val check = parse<Checks>(explain("asset.upload") { http.text(Request.Builder().url(url("assets/bulk-upload-check")).post(body.toString().asJson()).build()) }).results.firstOrNull()
        return check?.assetId?.takeIf { check.action == "reject" }
    }

    /** [major] is the server's version: up to 2 it wants to know which phone a file comes from, later ones refuse to be told. */
    suspend fun upload(file: File, name: String, type: String, modifiedAt: Long, checksum: String, major: Int, onBytes: (Long) -> Unit): Uploaded {
        val date = Instant.ofEpochMilli(modifiedAt).toString()
        val form = MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("fileCreatedAt", date).addFormDataPart("fileModifiedAt", date)
        if (major < 3) form.addFormDataPart("deviceAssetId", "$name-$modifiedAt-${file.length()}").addFormDataPart("deviceId", "rak")
        form.addFormDataPart("assetData", name, FileBody(file, 0, type, onBytes))
        val request = Request.Builder().url(url("assets")).header("x-immich-checksum", checksum).post(form.build()).build()
        return parse(explain("asset.upload") { http.text(request) })
    }

    suspend fun addToAlbum(album: String, asset: String) {
        val body = buildJsonObject { putJsonArray("ids") { add(asset) } }
        explain("albumAsset.create") { http.text(Request.Builder().url(url("albums/$album/assets")).put(body.toString().asJson()).build()) }
    }

    private suspend fun get(path: String, permission: String, query: HttpUrl.Builder.() -> Unit = {}): String =
        explain(permission) { http.text(Request.Builder().url(url(path).newBuilder().apply(query).build()).build()) }

    private fun url(path: String): HttpUrl = "https://$IMMICH_HOST/api/$path".toHttpUrl()

    private fun String.asJson() = toRequestBody("application/json".toMediaType())

    /** 401 and 403 have a cause that the owner can do something about. */
    private suspend fun <T> explain(permission: String, act: suspend () -> T): T = try {
        act()
    } catch (failure: HttpFailure) {
        val named = Regex("Missing required permission: ([\\w.]+)").find(failure.body)?.groupValues?.get(1)
        throw when (failure.code) {
            401 -> ImmichFailure(ImmichTrouble.KeyRefused)
            403 -> ImmichFailure(ImmichTrouble.MissingPermission(named ?: permission))
            else -> failure
        }
    }

    private fun instant(text: String): Long = try { Instant.parse(text).toEpochMilli() } catch (_: DateTimeParseException) { 0 }

    /** "0:01:02.500" up to version 2, milliseconds since. */
    private fun seconds(duration: JsonPrimitive?): Int? {
        if (duration == null || duration is JsonNull) return null
        if (!duration.isString) return duration.content.toLongOrNull()?.div(1_000)?.toInt()
        val parts = duration.content.substringBefore('.').split(':').map { it.toIntOrNull() ?: return null }
        return parts.fold(0) { sum, part -> sum * 60 + part }
    }

    companion object {
        /** For the image loader. The address stays the same wherever the server is, so a picture is fetched once. */
        fun thumbnail(id: String) = "https://$IMMICH_HOST/api/assets/$id/thumbnail?size=thumbnail"
        fun preview(id: String) = "https://$IMMICH_HOST/api/assets/$id/thumbnail?size=preview"
        fun video(id: String) = "https://$IMMICH_HOST/api/assets/$id/video/playback"
    }
}
