package id.rak.app.data.files

import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The only way utiefile writes a ZIP. Pictures, music and videos are packed already, so they go in as they are; the rest gets smaller.
 *
 * Never call [setLevel]: on Android 11 a level that changes between two files damages everything after it, without any error.
 * That is why there is one packer for each of the two levels here.
 */
class SteadyZip(out: OutputStream) : ZipOutputStream(out) {
    private val packer = def
    private val keeper = Deflater(Deflater.NO_COMPRESSION, true)

    /** Starts the next file. [asIs] when packing it again would only cost time and battery. */
    fun start(entry: ZipEntry, asIs: Boolean) {
        closeEntry()
        def = if (asIs) keeper else packer
        putNextEntry(entry)
    }

    override fun close() = try { super.close() } finally { packer.end(); keeper.end() }
}
