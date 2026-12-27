package id.rak.app.data.music

import androidx.room.Room
import id.rak.app.data.db.RakDatabase
import id.rak.app.data.files.PathChange
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private const val DAY = 24 * 60 * 60 * 1000L

@RunWith(RobolectricTestRunner::class)
class MusicRepositoryTest {
    private val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), RakDatabase::class.java).build()
    private val source = object : AudioSource {
        var files: List<AudioFile>? = emptyList()
        var onScan: (() -> Unit)? = null
        override val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        override fun scan() = files.also { onScan?.invoke() }
    }
    private var now = 1_800_000_000_000
    private val onDisk = mutableSetOf<String>()
    private val music = MusicRepository(database.songs(), source, { it in onDisk }, { now })

    @After fun close() = database.close()

    private fun file(path: String, title: String? = "Kaset Biru", artist: String? = "Nada Sore", size: Long = 12_100_000, duration: Long = 302_000) =
        AudioFile(path, path.hashCode().toLong(), title, artist, "Sisi B", 7, 2, duration, size, 1, 2)
    private suspend fun index(vararg files: AudioFile) {
        source.files = files.toList()
        onDisk.clear(); onDisk += files.map { it.path }
        music.sync()
    }
    private suspend fun visible() = music.songs.first().map { it.path }

    @Test // AC-10-1
    fun `new songs appear, changed tags are taken over, likes stay`() = runBlocking {
        index(file("/m/a.mp3"))
        music.setLiked("/m/a.mp3", true)
        music.markPlayed("/m/a.mp3")
        val id = music.find("/m/a.mp3")!!.id
        index(file("/m/a.mp3", title = "Kaset Biru (versi lain)"), file("/m/édith.mp3", title = "Édith"))
        val song = music.find("/m/a.mp3")!!
        assertEquals("Kaset Biru (versi lain)", song.title)
        assertEquals(id, song.id)
        assertEquals(1, song.playCount)
        assertNotNull(song.likedAt)
        assertEquals("edith nada sore sisi b edith.mp3", music.find("/m/édith.mp3")!!.searchKey)
    }

    @Test
    fun `a song that arrives during the first look is not missed`() = runBlocking {
        source.files = listOf(file("/m/a.mp3"))
        source.onScan = {
            source.onScan = null
            source.files = listOf(file("/m/a.mp3"), file("/m/baru.mp3", size = 1))
            source.changes.tryEmit(Unit)
        }
        val syncing = launch(Dispatchers.Default) { music.keepInSync() }
        withTimeout(10_000) { music.songs.first { it.size == 2 } }
        syncing.cancel()
    }

    @Test // FR-10
    fun `missing tags fall back to the file name`() = runBlocking {
        index(file("/m/Rekaman 12.m4a", title = " ", artist = null))
        val song = music.find("/m/Rekaman 12.m4a")!!
        assertEquals("Rekaman 12", song.title)
        assertNull(song.artist)
    }

    @Test // DATABASE, invariant 2
    fun `a vanished song is hidden, waits for 30 days and comes back with its like`() = runBlocking {
        index(file("/m/a.mp3"), file("/m/b.mp3", size = 1))
        music.setLiked("/m/a.mp3", true)
        index(file("/m/b.mp3", size = 1))
        assertEquals(listOf("/m/b.mp3"), visible())
        now += 29 * DAY
        index(file("/m/a.mp3"), file("/m/b.mp3", size = 1))
        assertNotNull(music.find("/m/a.mp3")!!.likedAt)
        index(file("/m/b.mp3", size = 1))
        now += 31 * DAY
        index(file("/m/b.mp3", size = 1))
        assertEquals(1, database.songs().all().size)
    }

    @Test // DATABASE, invariant 3
    fun `a song moved by another app is recognised`() = runBlocking {
        index(file("/m/a.mp3"))
        music.setLiked("/m/a.mp3", true)
        index(file("/m/Akustik/a.mp3"))
        assertEquals(listOf("/m/Akustik/a.mp3"), visible())
        assertNotNull(music.find("/m/Akustik/a.mp3")!!.likedAt)
        // A copy is not a move: the first one is still there.
        index(file("/m/Akustik/a.mp3"), file("/n/a.mp3"))
        assertNull(music.find("/n/a.mp3")!!.likedAt)
        assertEquals(2, database.songs().all().size)
    }

    @Test
    fun `what the index has not noticed yet is not lost`() = runBlocking {
        index(file("/m/a.mp3"))
        source.files = emptyList() // the index is being rebuilt, the file is there
        music.sync()
        assertEquals(listOf("/m/a.mp3"), visible())
        source.files = null // no permission
        onDisk.clear()
        music.sync()
        assertEquals(listOf("/m/a.mp3"), visible())
    }

    @Test // DATABASE, invariant 1
    fun `moving and renaming through utiefile keeps the same row, also inside a folder`() = runBlocking {
        index(file("/m/100% a/x.mp3"), file("/m/100% ab/y.mp3", size = 2), file("/n/x.mp3", size = 3))
        music.setLiked("/m/100% a/x.mp3", true)
        val id = music.find("/m/100% a/x.mp3")!!.id
        music.onPathsChanged(listOf(PathChange("/m/100% a", "/m/Baru")))
        assertEquals(id, music.find("/m/Baru/x.mp3")!!.id)
        assertNotNull(music.find("/m/100% ab/y.mp3"))
        // Onto a place where a replaced song used to be.
        music.onPathsChanged(listOf(PathChange("/n/x.mp3", null), PathChange("/m/Baru/x.mp3", "/n/x.mp3")))
        assertEquals(id, music.find("/n/x.mp3")!!.id)
        assertEquals("kaset biru nada sore sisi b x.mp3", music.find("/n/x.mp3")!!.searchKey)
        music.onPathsChanged(listOf(PathChange("/n/x.mp3", null)))
        assertEquals(listOf("/m/100% ab/y.mp3"), visible())
        music.onPathsChanged(listOf(PathChange(null, "/n/x.mp3"))) // restored from the Trash, the index reports it
        onDisk += "/n/x.mp3"
        source.files = listOf(file("/m/100% ab/y.mp3", size = 2), file("/n/x.mp3", size = 3))
        music.sync()
        assertNotNull(music.find("/n/x.mp3")!!.likedAt)
    }

    @Test // P3-T01
    fun `2000 songs sync within 5 seconds`() = runBlocking {
        val files = Array(2_000) { file("/m/album ${it / 12}/lagu $it.mp3", title = "Lagu $it", size = it.toLong()) }
        val first = measureTimeMillis { index(*files) }
        val again = measureTimeMillis { index(*files) }
        assertEquals(2_000, visible().size)
        assertTrue("$first ms, then $again ms", first < 5_000 && again < 5_000)
        assertEquals(2_000, music.findAll(files.map { it.path }).size)
    }
}
