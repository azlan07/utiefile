package id.rak.app.ui.music

import id.rak.app.MusicSamples
import id.rak.app.data.db.SongEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryTest {
    private val base = MusicSamples.songs[0]
    private fun song(title: String, artist: String? = "A", album: String? = "Album", albumId: Long? = 1, track: Int? = null, path: String = "/s/0/Musik/$title.mp3") =
        base.copy(id = title.hashCode().toLong(), title = title, artist = artist, album = album, albumId = albumId, track = track, path = path, lastPlayedAt = null, addedAt = 0)
    private val List<SongEntity>.titles get() = map { it.title }

    @Test
    fun `titles are ordered the way people read them`() {
        assertEquals(listOf("lagu 2", "Lagu 10", "Élan", "Zaman").sortedBy { listOf("Élan", "lagu 2", "Lagu 10", "Zaman").indexOf(it) },
            listOf(song("Zaman"), song("Lagu 10"), song("Élan"), song("lagu 2")).sortedFor(SongSort.Title).titles)
    }

    @Test
    fun `songs without an artist come last when sorting by artist`() {
        val songs = listOf(song("x", artist = null), song("b", artist = "Zara"), song("a", artist = "Zara"), song("c", artist = "Ahmad"))
        assertEquals(listOf("c", "a", "b", "x"), songs.sortedFor(SongSort.Artist).titles)
    }

    @Test
    fun `newest first when sorting by date`() =
        assertEquals(listOf("baru", "lama"), listOf(song("lama").copy(addedAt = 1), song("baru").copy(addedAt = 2)).sortedFor(SongSort.Added).titles)

    @Test
    fun `two albums of the same name stay apart and songs without a tag are no album`() {
        val albums = albumsOf(listOf(song("a", "Satu", "Terbaik", 1), song("b", "Dua", "Terbaik", 2), song("c", "Dua", null, 3)))
        assertEquals(listOf("Satu" to 1, "Dua" to 1).toSet(), albums.map { it.detail to it.songs.size }.toSet())
    }

    @Test
    fun `an album plays by track number and names its artist only when there is one`() {
        val album = albumsOf(listOf(song("b", "X", track = 2), song("a", "Y", track = 3), song("c", "X", track = 1), song("d", "X"))).single()
        assertEquals(listOf("c", "b", "a", "d"), album.songs.titles)
        assertEquals(null, album.detail)
    }

    @Test
    fun `artists written differently are one artist`() =
        assertEquals(listOf(2), artistsOf(listOf(song("a", "Pesisir"), song("b", "pesisir"), song("c", null))).map { it.songs.size })

    @Test
    fun `folders hold only their own songs, in the order of the files`() {
        val folders = foldersOf(listOf(song("z", path = "/m/Konser/10.mp3"), song("y", path = "/m/Konser/9.mp3"), song("x", path = "/m/lain.mp3")))
        assertEquals(listOf("Konser" to listOf("y", "z"), "m" to listOf("x")), folders.map { it.name to it.songs.titles })
    }

    @Test
    fun `the shelf shows what was heard last, then what is new`() {
        fun album(name: String, playedAt: Long?, addedAt: Long) = song(name, album = name, albumId = name.hashCode().toLong()).copy(lastPlayedAt = playedAt, addedAt = addedAt)
        val albums = albumsOf(listOf(album("lama", null, 1), album("baru", null, 9), album("tadi", 50, 2), album("kemarin", 40, 3), album("e", null, 8), album("f", null, 7)))
        assertEquals(listOf("tadi", "kemarin", "baru", "e", "f"), shelfOf(albums).map { it.name })
    }

    @Test
    fun `voice notes are left out unless asked for`() {
        val songs = listOf(song("lagu"), song("pesan suara").copy(durationMs = 12_000))
        assertEquals(listOf("lagu"), songs.withoutShort(true).titles)
        assertEquals(2, songs.withoutShort(false).size)
    }
}
