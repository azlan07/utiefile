package id.rak.app.data.storage

import id.rak.app.core.FileKind
import id.rak.app.data.files.FileEntry
import org.junit.Assert.assertEquals
import org.junit.Test

private const val GB = 1_000_000_000L

class UsageTest {
    private fun file(path: String, size: Long) = FileEntry(path, path.substringAfterLast('/'), false, size, 0)

    @Test // TESTING 9
    fun `the example of the PRD leaves 12,7 GB for apps`() {
        val readable = mapOf(
            FileKind.Photo to 31_400_000_000, FileKind.Video to 24_800_000_000, FileKind.Audio to 9_600_000_000,
            FileKind.Document to 2_100_000_000, FileKind.Other to 3_600_000_000,
        )
        val shelf = usageOf(84_200_000_000, readable)
        assertEquals(12_700_000_000, shelf[FileKind.App])
        assertEquals(84_200_000_000, shelf.values.sum()) // AC-02-1
    }

    @Test
    fun `apps never go below zero`() = assertEquals(0L, usageOf(5, mapOf(FileKind.Photo to 9L))[FileKind.App])

    @Test
    fun `only files of the phone's own memory count, APK files belong to the apps, the Trash to the rest`() {
        val files = listOf(
            file("/storage/emulated/0/DCIM/a.jpg", 3 * GB), file("/storage/emulated/0/DCIM/b.heic", GB), file("/storage/1234-ABCD/c.jpg", 7 * GB),
            file("/storage/emulated/0/Music/a.mp3", 2 * GB), file("/storage/emulated/0/Download/a.apk", GB), file("/storage/emulated/0/x.bin", GB),
            FileEntry("/storage/emulated/0/Foto", "Foto", true, 4_096, 0),
        )
        val shelf = usageOf(20 * GB, readableOf(files, "/storage/emulated/0", trashBytes = 2 * GB))
        assertEquals(
            mapOf(FileKind.Photo to 4 * GB, FileKind.Video to 0, FileKind.App to 11 * GB, FileKind.Audio to 2 * GB, FileKind.Other to 3 * GB, FileKind.Document to 0),
            shelf,
        )
    }
}
