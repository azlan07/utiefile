package id.rak.app.data.share

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrCodeTest {
    private fun drawn(code: QrCode) = (0 until code.size).joinToString("\n") { y -> (0 until code.size).joinToString("") { x -> if (code[x, y]) "1" else "0" } }

    /** For a look with a real reader: QR_OUT=folder ./gradlew …, then scripts/read-qr.py folder. */
    @Test // AC-22-4
    fun `every length up to the largest has a code`() {
        val folder = System.getenv("QR_OUT")?.let(::File)
        for (length in 1..213) {
            val text = "http://192.168.100.200:8090/abcdefghjk/".repeat(6).take(length)
            val code = QrCode.of(text)!!
            assertEquals(0, (code.size - 17) % 4)
            folder?.resolve("$length.txt")?.writeText(text + "\n" + drawn(code))
        }
        assertNull(QrCode.of("x".repeat(214)))
    }

    /** These were read back by zxing-cpp 3.2.2 on 2026-12-27, so they are known to be right. */
    @Test
    fun `codes are the ones that a reader has read`() {
        assertEquals(GOLDEN, listOf(10, 31, 62, 100, 150, 213).associateWith { drawn(QrCode.of("http://192.168.100.200:8090/abcdefghjk/".repeat(6).take(it))!!).hashCode() })
    }

    private companion object {
        val GOLDEN = mapOf(10 to 1429627196, 31 to -937065487, 62 to 1200090463, 100 to 1497258359, 150 to 788511854, 213 to 2094125186)
    }
}
