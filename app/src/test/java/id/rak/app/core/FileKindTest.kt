package id.rak.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class FileKindTest {
    @Test
    fun `the extension decides, whatever its case`() {
        val expected = mapOf(
            "IMG_1.JPG" to FileKind.Photo, "a.heic" to FileKind.Photo, "film.mkv" to FileKind.Video,
            "lagu.flac" to FileKind.Audio, "lagu.opus" to FileKind.Audio, "rak.apk" to FileKind.App,
            "surat.docx" to FileKind.Document, "arsip.tar.gz" to FileKind.Other, "README" to FileKind.Other, ".nomedia" to FileKind.Other,
        )
        expected.forEach { (name, kind) -> assertEquals(name, kind, FileKind.of(name)) }
    }
}
