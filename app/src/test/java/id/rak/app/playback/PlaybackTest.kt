package id.rak.app.playback

import android.content.Intent
import android.media.AudioManager
import android.os.Environment
import android.os.Looper
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import id.rak.app.Outside
import id.rak.app.RakApp
import id.rak.app.TestAccess
import id.rak.app.data.cloud.drive.FakeDrive
import id.rak.app.data.cloud.drive.FakeGoogle
import id.rak.app.data.cloud.immich.FakeNetworks
import id.rak.app.data.prefs.SecretStore
import javax.crypto.KeyGenerator
import id.rak.app.data.files.PathChange
import java.io.File
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config

/** The real service with a real player and real sound files, driven through a real MediaController. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaybackTest {
    private val app = RuntimeEnvironment.getApplication() as RakApp
    private val container get() = app.container
    private val drive = FakeDrive()
    private lateinit var folder: File
    private lateinit var service: ServiceController<PlaybackService>
    private lateinit var playback: PlaybackController

    @Before
    fun setUp() {
        TestAccess.freshInstall()
        val key = KeyGenerator.getInstance("AES").generateKey()
        app.outside = {
            object : Outside(app) {
                override val google = FakeGoogle()
                override val driveAt = drive.server.url
                override val networks = FakeNetworks()
                override val secrets = SecretStore { key }
            }
        }
        folder = Environment.getExternalStorageDirectory().resolve("Musik").apply { mkdirs() }
        startService()
    }

    @After
    fun tearDown() {
        playback.stop()
        service.destroy()
        drive.close()
    }

    private fun startService() {
        service = Robolectric.buildService(PlaybackService::class.java).create()
        val session = service.get().onGetSession(MediaSession.ControllerInfo.createTestOnlyControllerInfo(app.packageName, 0, 0, 0, 0, true, android.os.Bundle.EMPTY, false))!!
        playback = PlaybackController(container.music, container.queueFiles, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) {
            MediaController.Builder(app, session.token).buildAsync().await()
        }
        playback.start()
        idle()
    }

    private fun idle(millis: Long = 50) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    /** Room, the player and the controller each have their own thread, so the outcome is waited for. */
    private fun until(what: String, condition: () -> Boolean) {
        val end = System.nanoTime() + 8_000_000_000
        while (!condition()) {
            if (System.nanoTime() > end) throw AssertionError("$what did not happen: ${playback.state.value}")
            idle()
            Thread.sleep(5)
        }
    }

    /** Not runBlocking: the service saves from the main thread, which must go on meanwhile. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> waitFor(block: suspend () -> T): T = CoroutineScope(Dispatchers.IO).async { block() }.let { result ->
        until("an answer") { result.isCompleted }
        result.getCompleted()
    }

    private fun song(name: String, seconds: Int = 60): String = folder.resolve(name).also { it.writeBytes(wav(seconds)) }.path
    private fun songs(count: Int) = List(count) { song("lagu $it.wav") }
    private val state get() = playback.state.value
    private val queue get() = state.queue.map { File(it.path).nameWithoutExtension.removePrefix("lagu ") }

    @Test // P3-T02
    fun `play, pause, seek and next change what is playing`() {
        playback.play(songs(3), start = 1)
        until("playing") { state.playing && playback.positionMs() > 0 }
        assertEquals("lagu 1", state.current!!.title)
        assertEquals(60_000, state.durationMs)
        playback.toggle()
        until("pause") { !state.playing }
        playback.seekTo(0.5f)
        until("seek") { playback.positionMs() in 29_000..31_000 }
        assertEquals(0.5f, playback.progress(), 0.02f)
        playback.next()
        until("next") { state.index == 2 }
        playback.previous()
        until("previous") { state.index == 1 }
        playback.toggle()
        until("playing again") { state.playing }
    }

    @Test // AC-11-5
    fun `queue, song and position are back after the service died, paused`() {
        val paths = songs(4)
        playback.play(paths, start = 2)
        until("playing") { state.playing && state.durationMs > 0 }
        playback.cycleRepeat()
        playback.toggle()
        playback.seekTo(0.4f)
        until("seek") { state.repeat == Repeat.All && playback.positionMs() in 23_000..25_000 }
        until("queue saved") { waitFor { container.queueStore.load() }?.entries?.size == 4 }
        playback.stop()
        service.destroy()
        // While nothing runs, one song is renamed and another one is deleted without utiefile noticing.
        File(paths[2]).renameTo(folder.resolve("baru.wav"))
        waitFor { container.queueStore.onPathsChanged(listOf(PathChange(paths[2], folder.resolve("baru.wav").path))) }
        File(paths[0]).delete()
        startService()
        until("restored") { state.queue.size == 3 }
        assertEquals(listOf("1", "baru", "3"), queue)
        assertEquals("baru", state.current!!.title)
        assertTrue("${playback.positionMs()}", playback.positionMs() in 23_000..25_000)
        assertFalse(state.playing)
        assertEquals(Repeat.All, state.repeat)
        playback.seekToTime(48_000)
        until("seek before anything is played") { playback.positionMs() == 48_000L }
        playback.toggle()
        until("continues") { state.playing && playback.positionMs() > 48_000 }
    }

    @Test
    fun `a queue that was heard to the end does not come back at its last second`() {
        playback.play(songs(2), start = 1)
        until("playing") { state.playing && state.durationMs > 0 }
        playback.seekTo(0.98f)
        until("the end") { !state.playing && playback.positionMs() > 59_000 }
        until("saved") { waitFor { container.queueStore.load() }?.entries?.size == 2 }
        playback.stop()
        service.destroy()
        startService()
        until("restored") { state.queue.size == 2 }
        assertEquals("lagu 1", state.current!!.title)
        assertTrue("${playback.positionMs()}", playback.positionMs() < 1_000)
    }

    @Test
    fun `shuffle reorders what is to come and can be undone`() {
        playback.play(songs(12), start = 3)
        until("playing") { state.playing }
        val current = state.current!!.id
        playback.toggleShuffle()
        until("shuffled") { state.shuffled && queue.first() == "3" }
        assertEquals(current, state.current!!.id)
        assertEquals(0, state.index)
        assertEquals((0..11).map { "$it" }.toSet(), queue.toSet())
        assertNotEquals((0..11).map { "$it" }, queue)
        assertTrue(state.playing)
        playback.toggleShuffle()
        until("in order") { !state.shuffled && queue == (0..11).map { "$it" } }
        assertEquals(3, state.index)
        assertEquals(current, state.current!!.id)
    }

    @Test
    fun `shuffle all starts with any song and still knows the order`() {
        playback.play(songs(12), shuffled = true)
        until("playing") { state.playing && state.shuffled }
        assertEquals(12, queue.toSet().size)
        assertNotEquals((0..11).map { "$it" }, queue)
        playback.toggleShuffle()
        until("in order") { queue == (0..11).map { "$it" } }
    }

    @Test // AC-12-2
    fun `the queue can be changed while it plays`() {
        val paths = songs(5)
        playback.play(paths.take(4))
        until("playing") { state.playing }
        playback.move(3, 1)
        until("moved") { queue == listOf("0", "3", "1", "2") }
        playback.remove(state.queue[2].id)
        until("removed") { queue == listOf("0", "3", "2") }
        playback.add(listOf(paths[4]), next = true)
        until("added") { queue == listOf("0", "4", "3", "2") }
        assertTrue(state.playing)
        assertEquals(0, state.index)
    }

    @Test // AC-13-4
    fun `renaming the song that plays does not interrupt it`() {
        val paths = songs(2)
        playback.play(paths)
        until("playing") { state.playing && playback.positionMs() > 500 }
        val target = folder.resolve("ganti nama.wav")
        File(paths[0]).renameTo(target)
        container.queueFiles.onPathsChanged(listOf(PathChange(paths[0], target.path)))
        until("new path") { state.current!!.path == target.path }
        assertTrue(state.playing)
        val at = playback.positionMs()
        assertTrue(at > 0)
        playback.seekTo(0.9f) // opens the file again
        until("goes on") { state.playing && playback.positionMs() > 54_000 }
        assertEquals(0, state.index)
    }

    @Test // AC-13-5
    fun `deleting the song that plays jumps to the next one`() {
        val paths = songs(3)
        playback.play(paths)
        until("playing") { state.playing }
        File(paths[0]).delete()
        container.queueFiles.onPathsChanged(listOf(PathChange(paths[0], null)))
        until("next") { queue == listOf("1", "2") && state.current!!.title == "lagu 1" }
        until("still playing") { state.playing }
        container.queueFiles.onPathsChanged(listOf(PathChange(folder.path, null)))
        until("empty") { state.queue.isEmpty() }
        assertNull(state.current)
    }

    @Test
    fun `a broken file is skipped and named`() {
        val broken = folder.resolve("rusak.mp3").apply { writeText("ini bukan musik") }.path
        val names = mutableListOf<String>()
        val listening = CoroutineScope(Dispatchers.Main.immediate).launch { playback.failures.collect { names += it } }
        playback.play(listOf(broken, song("bagus.wav")))
        until("skipped") { state.index == 1 && state.playing && playback.positionMs() > 0 }
        assertEquals(listOf("rusak"), names)
        playback.play(listOf(broken))
        until("gives up") { names.size == 2 && !state.playing }
        listening.cancel()
    }

    @Test // AC-18-2, Drive
    fun `songs in Drive are heard without being downloaded first`() {
        val songs = listOf("Hujan", "Senja").map { drive.add("$it.wav", type = "audio/wav").apply { content = wav(600) } } // longer than what a player fetches ahead
        waitFor { container.cloud.driveAuth.begin { "a@b.c" } }
        playback.play(songs.map { container.cloud.driveApi.mediaUrl(it.id) }, titles = listOf("Hujan", "Senja"))
        until("playing") { state.playing && playback.positionMs() > 0 }
        assertEquals("Hujan", state.current!!.title)
        playback.seekTo(0.9f)
        until("seek") { state.playing && playback.positionMs() > 540_000 }
        assertTrue(drive.server.requests.any { it["range"].orEmpty().startsWith("bytes=4") })
        playback.next()
        until("next") { state.playing && state.current!!.title == "Senja" }
    }

    @Test // AC-16-1
    fun `sleeping at the end of the song stops exactly there and goes on with the next one later`() {
        playback.play(songs(3))
        until("playing") { state.playing && state.durationMs > 0 }
        container.sleepTimer.start(SleepAfter.Song)
        playback.seekTo(0.97f)
        until("asleep") { !state.playing && container.sleepTimer.state.value == null }
        assertEquals("not a second of the next song", 0, state.index)
        playback.toggle()
        until("the next song") { state.playing && state.index == 1 }
    }

    @Test // AC-17-2
    fun `unplugging the headset pauses only if the owner wants that`() {
        fun unplug() { app.sendBroadcast(Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY)); idle() }
        playback.play(songs(1))
        until("playing") { state.playing }
        unplug()
        until("pause") { !state.playing }
        waitFor { container.settings.setPauseOnUnplug(false) }
        until("the setting has arrived") { idle(); service.get().pausesOnUnplug == false }
        playback.toggle()
        until("playing") { state.playing }
        unplug()
        idle(500)
        assertTrue(state.playing)
    }

    @Test // AC-16-1
    fun `the timer pauses the music after its time`() {
        playback.play(listOf(song("panjang.wav", 60)))
        until("playing") { state.playing }
        playback.cycleRepeat()
        container.sleepTimer.start(SleepAfter.Minutes15)
        idle(Duration.ofMinutes(15).toMillis() + 6_000)
        until("asleep") { !state.playing && container.sleepTimer.state.value == null }
    }
}

/** Silence, mono, 8 kHz, 8 bit: a minute takes 480 KB. [claimed] is the length that the header promises. */
internal fun wav(seconds: Int, claimed: Int = seconds): ByteArray {
    val size = 8_000 * claimed
    val header = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        .put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
        .putInt(8_000).putInt(8_000).putShort(1).putShort(8).put("data".toByteArray()).putInt(size)
    return header.array() + ByteArray(8_000 * seconds) { -128 }
}
