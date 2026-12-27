package id.rak.app.data.vault

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultFormatTest {
    private val master = ByteArray(32) { it.toByte() }
    private fun meta(size: Int) = LockedMeta("Surat rahasia é.pdf", "/storage/emulated/0/Dokumen", size.toLong(), 1_700_000_000_000)
    private fun lock(content: ByteArray) = ByteArrayOutputStream().also { VaultFormat.lock(master, meta(content.size), ByteArrayInputStream(content), it) }.toByteArray()
    private fun open(locked: ByteArray, key: ByteArray = master) = VaultFormat.open(key, ByteArrayInputStream(locked)).let { (meta, content) -> meta to content.readBytes() }

    @Test
    fun `every length comes back, also around the ends of the pieces`() {
        val head = 24 + 16
        val first = VaultFormat.PIECE - (lock(ByteArray(0)).size - head) // what fits next to the metadata
        for (size in listOf(0, 1, first - 1, first, first + 1, first + VaultFormat.PIECE - 1, first + VaultFormat.PIECE, first + VaultFormat.PIECE + 1, 700_000)) {
            val content = ByteArray(size) { (it * 31 + it / 251).toByte() }
            // The metadata holds the size, so its own length moves a little; one more or less is still an end.
            val (meta, back) = open(lock(content))
            assertEquals(meta(size), meta)
            assertArrayEquals("$size", content, back)
        }
    }

    @Test // AC-23-1
    fun `nothing can be read without the key, and the same file never looks the same`() {
        val content = "isi yang tidak boleh terlihat".repeat(100).toByteArray()
        val locked = lock(content)
        val seen = String(locked, Charsets.ISO_8859_1)
        for (word in listOf("rahasia", "Dokumen", "emulated", "terlihat", "pdf")) assertFalse(word, word in seen)
        assertFalse(locked.contentEquals(lock(content)))
        assertThrows(DamagedException::class.java) { open(locked, ByteArray(32)) }
    }

    @Test // AC-23-2
    fun `one changed byte anywhere is noticed`() {
        val locked = lock(ByteArray(200_000) { it.toByte() })
        for (at in (0 until 60) + listOf(65_000, 65_599, 65_600, 100_000, locked.size - 17, locked.size - 1)) {
            val changed = locked.copyOf().also { it[at] = (it[at] + 1).toByte() }
            assertThrows("byte $at", DamagedException::class.java) { open(changed) }
        }
    }

    @Test // AC-23-2
    fun `a file that was cut short, made longer or put together anew is noticed`() {
        val locked = lock(ByteArray(300_000) { it.toByte() })
        val piece = VaultFormat.PIECE + 16
        for (length in listOf(0, 3, 24, 40, 24 + piece, 24 + 2 * piece, 24 + 2 * piece + 5, locked.size - 1)) assertThrows("$length", DamagedException::class.java) { open(locked.copyOf(length)) }
        assertThrows(DamagedException::class.java) { open(locked + 1) }
        val swapped = locked.copyOfRange(0, 24) + locked.copyOfRange(24 + piece, 24 + 2 * piece) + locked.copyOfRange(24, 24 + piece) + locked.copyOfRange(24 + 2 * piece, locked.size)
        assertThrows(DamagedException::class.java) { open(swapped) }
        val other = lock(ByteArray(300_000) { it.toByte() })
        assertThrows("a piece of another file", DamagedException::class.java) { open(locked.copyOf(24 + piece) + other.copyOfRange(24 + piece, other.size)) }
    }

    @Test // AC-23-5
    fun `the password opens the key, a wrong one does not`() {
        val lock = PasswordLock.of(master, "kopi susu é", rounds = 1_000)
        assertArrayEquals(master, lock.open("kopi susu é"))
        assertArrayEquals("the same letter written in another way", master, lock.open("kopi susu e\u0301"))
        assertNull(lock.open("kopi susu"))
        assertNull(lock.open("Kopi susu é"))
        val read = PasswordLock.read(lock.write())
        assertEquals(lock, read)
        assertNotNull(read!!.open("kopi susu é"))
        assertFalse("kopi" in String(lock.write()))
        assertNull(PasswordLock.read("bukan json".toByteArray()))
        assertNull("hours of work from a stranger", lock.copy(rounds = Int.MAX_VALUE).open("kopi susu é"))
        assertNull(lock.copy(key = "%%%").open("kopi susu é"))
        assertTrue(PasswordLock.ROUNDS >= 600_000)
    }
}
