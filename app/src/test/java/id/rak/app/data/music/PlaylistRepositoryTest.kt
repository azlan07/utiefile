package id.rak.app.data.music

import androidx.room.Room
import id.rak.app.data.db.RakDatabase
import id.rak.app.data.files.PathChange
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PlaylistRepositoryTest {
    private val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), RakDatabase::class.java).build()
    private var files = emptyList<AudioFile>()
    private val source = object : AudioSource {
        override val changes = MutableSharedFlow<Unit>()
        override fun scan() = files
    }
    private val music = MusicRepository(database.songs(), source, { path -> files.any { it.path == path } }, { 1_800_000_000_000 })
    private val playlists = PlaylistRepository(database.playlists(), music.songs, { 5 })

    @After fun close() = database.close()

    private suspend fun index(vararg paths: String) {
        files = paths.map { AudioFile(it, it.hashCode().toLong(), it.substringAfterLast('/'), "Nada Sore", "Sisi B", 7, 2, 200_000, it.hashCode().toLong(), 1, 2) }
        music.sync()
    }
    private suspend fun ids(vararg paths: String) = paths.map { music.find(it)!!.id }
    private suspend fun shown() = playlists.playlists.first().associate { list -> list.name to list.songs.map { it.path.substringAfterLast('/') } }

    @Test // AC-14-1
    fun `a playlist is created, filled, renamed, put in another order and deleted`() = runBlocking {
        index("/m/a", "/m/b", "/m/c")
        val id = playlists.create("Pagi")
        assertEquals(mapOf("Pagi" to emptyList<String>()), shown())
        assertEquals(3, playlists.add(id, ids("/m/a", "/m/b", "/m/c")))
        playlists.reorder(id, ids("/m/c", "/m/a", "/m/b"))
        playlists.rename(id, "Malam")
        assertEquals(mapOf("Malam" to listOf("c", "a", "b")), shown())
        playlists.remove(id, ids("/m/a").single())
        assertEquals(mapOf("Malam" to listOf("c", "b")), shown())
        playlists.delete(id)
        assertEquals(emptyMap<String, List<String>>(), shown())
        assertEquals("the songs stay", 3, music.songs.first().size)
    }

    @Test // AC-14-2
    fun `a song that utiefile moves stays in its playlists`() = runBlocking {
        index("/m/a", "/m/b")
        playlists.create("Pagi", ids("/m/a", "/m/b"))
        music.onPathsChanged(listOf(PathChange("/m", "/musik")))
        assertEquals(listOf("/musik/a", "/musik/b"), playlists.playlists.first().single().songs.map { it.path })
    }

    @Test
    fun `a song is in a playlist only once`() = runBlocking {
        index("/m/a", "/m/b")
        val id = playlists.create("Pagi", ids("/m/a", "/m/a"))
        assertEquals(1, playlists.add(id, ids("/m/a", "/m/b")))
        assertEquals(0, playlists.add(id, ids("/m/a", "/m/b")))
        assertEquals(mapOf("Pagi" to listOf("a", "b")), shown())
    }

    @Test
    fun `songs that are away for a while keep their place, also when the others are moved`() = runBlocking {
        index("/m/a", "/m/b", "/m/c", "/m/d")
        val id = playlists.create("Pagi", ids("/m/a", "/m/b", "/m/c", "/m/d"))
        val (a, _, c, d) = ids("/m/a", "/m/b", "/m/c", "/m/d")
        index("/m/a", "/m/c", "/m/d") // the SD card with b is out
        assertEquals(mapOf("Pagi" to listOf("a", "c", "d")), shown())
        playlists.reorder(id, listOf(d, a, c))
        index("/m/a", "/m/b", "/m/c", "/m/d")
        assertEquals(mapOf("Pagi" to listOf("d", "b", "a", "c")), shown())
    }

    @Test
    fun `an order that is no longer up to date loses nothing`() = runBlocking {
        index("/m/a", "/m/b", "/m/c")
        val (a, b, c) = ids("/m/a", "/m/b", "/m/c")
        val id = playlists.create("Pagi", listOf(a, b, c))
        playlists.reorder(id, listOf(c, 999, a))
        assertEquals(setOf("a", "b", "c"), shown().getValue("Pagi").toSet())
        assertTrue(shown().getValue("Pagi").let { it.indexOf("c") < it.indexOf("a") })
    }

    @Test
    fun `songs that are gone are not added, and names are sorted naturally`() = runBlocking {
        index("/m/a")
        playlists.create("Lari 10", listOf(999, ids("/m/a").single()))
        playlists.create("lari 2")
        assertEquals(listOf("lari 2", "Lari 10"), playlists.playlists.first().map { it.name })
        assertEquals(listOf("a"), shown()["Lari 10"])
    }

    @Test
    fun `everything below a folder can be added in the order of the folder`() = runBlocking {
        index("/m/b/10", "/m/b/2", "/m/a", "/lain/x")
        assertEquals(listOf("/m/a", "/m/b/2", "/m/b/10"), music.songsIn(listOf("/m")).map { it.path })
        assertEquals(listOf("/lain/x", "/m/a"), music.songsIn(listOf("/lain/x", "/m/a", "/lain/x")).map { it.path })
    }
}
