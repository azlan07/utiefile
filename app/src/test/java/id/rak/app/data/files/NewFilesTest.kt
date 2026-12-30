package id.rak.app.data.files

import org.junit.Assert.assertEquals
import org.junit.Test

class NewFilesTest {
    private val now = 1_800_000_000_000
    private val minute = 60_000L
    private val day = 24 * 60 * minute

    private fun file(path: String, added: Long = 0, modified: Long = added, size: Long = 5, folder: Boolean = false) =
        FileEntry("/s/0/$path", path.substringAfterLast('/'), folder, size, modified, addedAt = added)

    private fun List<FileEntry>.names(count: Int = 4, gone: String = "?") = newest(count, now) { !it.endsWith(gone) }.map { it.name }

    @Test // AC-02-10
    fun `the four that arrived last, the latest first`() {
        val files = (1..9).map { file("Download/$it.pdf", added = now - it * day) }.shuffled()
        assertEquals(listOf("1.pdf", "2.pdf", "3.pdf", "4.pdf"), files.names())
    }

    @Test // AC-02-10
    fun `a file with an old date that was copied here today is new, one that was only changed today is not`() {
        val copied = file("Musik/lama.mp3", added = now - minute, modified = now - 900 * day)
        val changed = file("Dokumen/catatan.txt", added = now - 90 * day, modified = now)
        val downloaded = file("Download/kemarin.zip", added = now - day)
        assertEquals(listOf("lama.mp3", "kemarin.zip", "catatan.txt"), listOf(changed, downloaded, copied).names())
    }

    @Test
    fun `what Android found in one go is ordered by the date of the files`() {
        val card = (1..5).map { file("Kartu/$it.jpg", added = now - 5 * minute + it, modified = now - it * day) }
        assertEquals(listOf("1.jpg", "2.jpg", "3.jpg", "4.jpg"), card.shuffled().names())
    }

    @Test
    fun `without a day of arrival the date of the file counts, unless it lies in the future`() {
        val files = listOf(file("a.txt", modified = now - 2 * day), file("b.txt", modified = now - day), file("jam_salah.txt", modified = now + 400 * day))
        assertEquals(listOf("b.txt", "a.txt", "jam_salah.txt"), files.names())
    }

    @Test // AC-02-11
    fun `nothing hidden, empty, unfinished, or kept by an app for itself`() {
        val files = listOf(
            file("Download", added = now, folder = true), file(".nomedia", added = now), file("DCIM/.thumbnails/1.jpg", added = now), file("Download/film.mkv.part", added = now),
            file("Download/a.zip.crdownload", added = now), file("Download/kosong.txt", added = now, size = 0), file("Android/data/app/cache.jpg", added = now),
            file("Android/media/com.whatsapp/WhatsApp/Databases/msgstore.db.crypt14", added = now),
            file("Android/media/com.whatsapp/WhatsApp/Media/IMG-WA0001.jpg", added = now - day), file("Download/a.zip", added = now - 2 * day),
        )
        assertEquals(listOf("IMG-WA0001.jpg", "a.zip"), files.names())
    }

    @Test
    fun `a file that is gone makes room for the next`() {
        val files = (1..5).map { file("$it.pdf", added = now - it * day) }
        assertEquals(listOf("1.pdf", "3.pdf", "4.pdf", "5.pdf"), files.names(gone = "/2.pdf"))
    }
}
