package id.rak.app.data.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.LoadParams
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.core.graphics.createBitmap
import java.io.File
import java.io.IOException
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** One open PDF. */
interface PdfPages {
    val count: Int
    /** Height for each unit of width. */
    suspend fun ratio(page: Int): Float
    /** Null when this page cannot be drawn. */
    suspend fun render(page: Int, width: Int): Bitmap?
    suspend fun close()
}

sealed interface PdfOpening {
    class Ready(val pages: PdfPages) : PdfOpening
    /** Locked, or locked with another password than the one tried. */
    data object NeedsPassword : PdfOpening
    data object Broken : PdfOpening
    data object Missing : PdfOpening
}

/** Android opens PDFs with a password only since version 15. */
val pdfPasswordsWork get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

/** Opens [file] with Android's own reader, so no other code has to be trusted or carried along. */
suspend fun openPdf(file: File, password: String? = null): PdfOpening = withContext(Dispatchers.IO) {
    val handle = try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    } catch (_: IOException) {
        return@withContext PdfOpening.Missing
    }
    try {
        PdfOpening.Ready(PhonePdf(if (password != null && pdfPasswordsWork) unlocked(handle, password) else PdfRenderer(handle)))
    } catch (_: SecurityException) {
        handle.closeQuietly()
        PdfOpening.NeedsPassword
    } catch (_: Exception) { // IOException for what is no PDF, IllegalStateException and others for a damaged one
        handle.closeQuietly()
        PdfOpening.Broken
    }
}

@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
private fun unlocked(handle: ParcelFileDescriptor, password: String) = PdfRenderer(handle, LoadParams.Builder().setPassword(password).build())

private fun ParcelFileDescriptor.closeQuietly() = try { close() } catch (_: IOException) { }

/** Android allows one open page at a time and no two threads, so everything waits in one line. */
private class PhonePdf(private val renderer: PdfRenderer) : PdfPages {
    private val line = Mutex()
    private var closed = false
    override val count = renderer.pageCount

    override suspend fun ratio(page: Int): Float = onPage(page) { it.height.toFloat() / it.width.coerceAtLeast(1) } ?: A4

    override suspend fun render(page: Int, width: Int): Bitmap? = onPage(page) { open ->
        val height = (width.toLong() * open.height / open.width.coerceAtLeast(1)).coerceIn(1, 20_000).toInt()
        // Never more than this phone can draw at once. A smaller picture is only less sharp.
        val shrink = sqrt(MOST_PIXELS / (width.toFloat() * height)).coerceAtMost(1f)
        val bitmap = createBitmap((width * shrink).toInt().coerceAtLeast(1), (height * shrink).toInt().coerceAtLeast(1))
        bitmap.eraseColor(Color.WHITE)
        open.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        bitmap
    }

    private suspend fun <T> onPage(page: Int, use: (PdfRenderer.Page) -> T): T? = withContext(Dispatchers.IO) {
        line.withLock {
            if (closed) return@withLock null
            try {
                renderer.openPage(page).use(use)
            } catch (_: Exception) { // a damaged page must not take the others along
                null
            } catch (_: OutOfMemoryError) {
                null
            }
        }
    }

    override suspend fun close() = withContext(Dispatchers.IO) {
        line.withLock {
            if (!closed) renderer.close()
            closed = true
        }
    }

    private companion object {
        const val A4 = 1.414f
        const val MOST_PIXELS = 8_000_000f
    }
}
