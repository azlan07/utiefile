package id.rak.app.data.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LrcParserTest {
    @get:Rule val folder = TemporaryFolder()

    private fun lines(text: String) = parseLrc(text)!!.lines.map { it.atMs to it.text }

    @Test // TESTING 11
    fun `a stamp gives the time, several stamps in one line are supported`() {
        assertEquals(listOf(62_500L to "teks"), lines("[01:02.50]teks"))
        assertEquals(listOf(1_000L to "ulang", 5_000L to "tengah", 61_000L to "ulang"), lines("[00:01.00][01:01.00]ulang\n[00:05.00]tengah"))
    }

    @Test
    fun `all common ways to write a stamp are read`() {
        assertEquals(listOf(1_000L to "a", 2_300L to "b", 3_040L to "c", 4_005L to "d", 5_600L to "e", 6_010_000L to "f"), lines("[0:01]a\n[00:02.3]b\n[00:03.04]c\n[00:04.005]d\r\n[00:05:60]e\n[100:10]f"))
    }

    @Test
    fun `tags are not lyrics, the offset moves everything`() {
        assertEquals(listOf(9_500L to "a"), lines("\uFEFF[ti:Kaset Biru]\n[ar:Nada Sore]\n[offset:+500]\n[00:10.00]a"))
        assertEquals("never before the song", listOf(0L to "a"), lines("[offset:20000]\n[00:10.00]a"))
        assertEquals(listOf(10_250L to "a"), lines("[offset: -250]\n[00:10.00] a "))
    }

    @Test
    fun `stamps of single words are left out, square brackets in the text stay`() {
        assertEquals(listOf(1_000L to "la di da", 2_000L to "[reff] ayo"), lines("[00:01.00]<00:01.00>la <00:01.50>di <00:01.80>da\n[00:02.00][reff] ayo"))
    }

    @Test
    fun `the line for a moment is the last one that has begun`() {
        val lyrics = parseLrc("[00:10]a\n[00:20]\n[00:30]c")!!
        assertEquals(listOf(-1, 0, 0, 1, 2), listOf(0L, 10_000, 19_999, 20_000, 99_000).map(lyrics::lineAt))
        assertTrue(lyrics.timed)
    }

    @Test
    fun `text without stamps is shown without following the time`() {
        val lyrics = parseLrc("Baris satu\n\nBaris dua\n")!!
        assertFalse(lyrics.timed)
        assertEquals(listOf("Baris satu", "", "Baris dua"), lyrics.lines.map { it.text })
        assertEquals(-1, lyrics.lineAt(5_000))
        assertNull(parseLrc("  \n[ar:Nada Sore]\n"))
    }

    @Test // AC-15-1
    fun `the file beside the song is found and read, whatever its encoding`() {
        val song = folder.newFile("Lagu.v2.mp3").path
        assertNull(lyricsBeside(song))
        val lrc = folder.newFile("Lagu.v2.LRC")
        lrc.writeText("[00:01]café", Charsets.UTF_8)
        assertEquals("café", lyricsBeside(song)!!.lines.single().text)
        lrc.writeText("[00:01]café", Charsets.ISO_8859_1)
        assertEquals("café", lyricsBeside(song)!!.lines.single().text)
        lrc.writeText("[00:01]café", Charsets.UTF_16)
        assertEquals("café", lyricsBeside(song)!!.lines.single().text)
        lrc.writeBytes(ByteArray(3_000_000) { 'a'.code.toByte() })
        assertNull("not lyrics but something else", lyricsBeside(song))
    }
}
