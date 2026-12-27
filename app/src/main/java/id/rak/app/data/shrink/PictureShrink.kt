package id.rak.app.data.shrink

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream

/** How small. Pictures inside documents are looked at smaller, so they may lose more. */
enum class ShrinkLevel(val edge: Int, val quality: Int, val innerEdge: Int, val innerQuality: Int) {
    Light(3_000, 85, 2_200, 80), Medium(2_000, 80, 1_600, 70), Strong(1_280, 70, 1_100, 55),
}

/** Longest edge and format of a picture, without opening it. Null when the phone cannot read it. */
internal fun pictureSize(open: () -> java.io.InputStream?): BitmapFactory.Options? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open()?.use { BitmapFactory.decodeStream(it, null, options) }
    return options.takeIf { it.outWidth > 0 && it.outHeight > 0 }
}

/** At most [edge] on its longer side. It is never opened much larger than that: a picture of 200 megapixels would not fit into memory. Its colours stay in the colour space they came in. */
internal fun openPicture(edge: Int, open: () -> java.io.InputStream?): Bitmap? {
    val size = pictureSize(open) ?: return null
    val longest = maxOf(size.outWidth, size.outHeight)
    val options = BitmapFactory.Options().apply {
        inSampleSize = 1
        while (longest / (inSampleSize * 2) >= edge) inSampleSize *= 2
    }
    val bitmap = try { open()?.use { BitmapFactory.decodeStream(it, null, options) } } catch (_: OutOfMemoryError) { throw DocumentProblem(DocumentProblem.Reason.TooLarge) } ?: return null
    return fitted(bitmap, edge)
}

private fun fitted(bitmap: Bitmap, edge: Int): Bitmap {
    val longest = maxOf(bitmap.width, bitmap.height)
    if (longest <= edge) return bitmap
    val scale = edge.toFloat() / longest
    return Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true).also { if (it !== bitmap) bitmap.recycle() }
}

internal fun Bitmap.jpeg(quality: Int): ByteArray = ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()

/** Whether anything shows through. Many PNGs could, but do not. */
internal fun Bitmap.isSeeThrough(): Boolean {
    if (!hasAlpha()) return false
    val row = IntArray(width)
    for (y in 0 until height) { getPixels(row, 0, width, 0, y, width, 1); if (row.any { it ushr 24 < 250 }) return true }
    return false
}

private val KEPT = listOf(
    ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED, ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_SUBSEC_TIME, ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
    ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_SOFTWARE, ExifInterface.TAG_ARTIST, ExifInterface.TAG_COPYRIGHT, ExifInterface.TAG_IMAGE_DESCRIPTION, ExifInterface.TAG_USER_COMMENT,
    ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_EXPOSURE_BIAS_VALUE, ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, "ISOSpeedRatings", ExifInterface.TAG_FLASH, ExifInterface.TAG_WHITE_BALANCE, ExifInterface.TAG_METERING_MODE,
    ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF, ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF, ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF, ExifInterface.TAG_GPS_DATESTAMP, ExifInterface.TAG_GPS_TIMESTAMP,
)

/** Writes a smaller copy of a photo to [out]. Returns its ending without a dot. */
internal fun shrinkPicture(source: File, out: OutputStream, level: ShrinkLevel): String {
    val head = ByteArray(32).also { bytes -> source.inputStream().use { it.read(bytes) } }
    // Only the first picture of an animation would be left.
    if (String(head, 0, 4, Charsets.ISO_8859_1) == "RIFF" && String(head, 12, 4, Charsets.ISO_8859_1) == "VP8X" && head[20].toInt() and 2 != 0) throw DocumentProblem(DocumentProblem.Reason.Animated)
    var bitmap = openPicture(level.edge) { source.inputStream() } ?: broken()
    val old = try { ExifInterface(source.path) } catch (_: IOException) { null }
    // A HEIC is already turned when it is opened.
    val isJpeg = head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte()
    if (isJpeg || String(head, 0, 4, Charsets.ISO_8859_1) == "RIFF") turnOf(old)?.let { matrix -> bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true) }
    val ending = if (bitmap.isSeeThrough()) "webp" else "jpg"
    @Suppress("DEPRECATION") val format = if (ending == "jpg") Bitmap.CompressFormat.JPEG else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
    // Packed in memory first: Android's packer swallows what goes wrong while writing, and with it the reason.
    val packed = ByteArrayOutputStream()
    if (!bitmap.compress(format, level.quality, packed)) broken()
    packed.writeTo(out)
    return ending
}

/** Date, place and camera stay with a photo. */
internal fun keepNotes(from: File, to: File) = try {
    val old = ExifInterface(from.path)
    val new = ExifInterface(to.path)
    for (tag in KEPT) old.getAttribute(tag)?.let { new.setAttribute(tag, it) }
    new.setAttribute(ExifInterface.TAG_ORIENTATION, "1") // it stands upright by now, and Android would write 0
    new.saveAttributes()
} catch (_: IOException) { /* the picture matters more than its notes */ }

private fun turnOf(exif: ExifInterface?): Matrix? {
    val matrix = Matrix()
    when (exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
        2 -> matrix.setScale(-1f, 1f)
        3 -> matrix.setRotate(180f)
        4 -> matrix.setScale(1f, -1f)
        5 -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
        6 -> matrix.setRotate(90f)
        7 -> { matrix.setRotate(-90f); matrix.postScale(-1f, 1f) }
        8 -> matrix.setRotate(-90f)
        else -> return null
    }
    return matrix
}
