package id.rak.app.ui.music

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.media3.session.MediaSessionService
import androidx.test.platform.app.InstrumentationRegistry
import id.rak.app.FakeMediaIndex
import id.rak.app.MainActivity
import id.rak.app.MusicSamples
import id.rak.app.RakApp
import id.rak.app.TestAccess
import id.rak.app.playback.PlaybackService
import id.rak.app.playback.SleepAfter
import id.rak.app.playback.wav
import java.io.File
import java.io.RandomAccessFile
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config

/** Music from the folder on the screen to the player: real screens, real service, real player, real files. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp")
class MusicFlowTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var root: File
    private lateinit var service: ServiceController<PlaybackService>
    private val app get() = RuntimeEnvironment.getApplication() as RakApp
    private val container get() = app.container
    private val playback get() = app.container.playback.state.value

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            TestAccess.freshInstall(player = true)
            TestAccess.setFiles(true)
            root = Environment.getExternalStorageDirectory()
            for (name in listOf("Lagu/02 kedua.wav", "Lagu/01 pertama.wav", "Lagu/10 kesepuluh.wav", "Download/unduhan.wav")) root.resolve(name).apply { parentFile!!.mkdirs(); longSong(this) }
            root.resolve("Lagu/lirik.txt").writeText("la la")
            FakeMediaIndex(root).apply { tags["01 pertama.wav"] = "Pesisir" to "Garam"; tags["02 kedua.wav"] = "Pesisir" to "Garam" }.install()
            MusicSamples.withoutPictures()
            // The system binds services; here the test does.
            service = Robolectric.buildService(PlaybackService::class.java).create()
            val intent = Intent(MediaSessionService.SERVICE_INTERFACE).setClassName(app, PlaybackService::class.java.name)
            shadowOf(app).setComponentNameAndServiceForBindService(ComponentName(app, PlaybackService::class.java), service.get().onBind(intent))
        }
    }).around(compose)

    /** The simulated speaker swallows sound as fast as it arrives, so a minute would be over before the test looks. */
    private fun longSong(file: File) = RandomAccessFile(file, "rw").use {
        it.write(wav(0, claimed = 7_200))
        it.setLength(44 + 8_000L * 7_200)
    }

    @After fun stopService() { service.destroy() }

    @Before fun ready() = waitFor(hasTestTag("tab-Files"))

    private fun waitFor(matcher: SemanticsMatcher) = until("$matcher") { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForNo(matcher: SemanticsMatcher) = until("no $matcher") { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }

    /** The player's messages run on the main looper, which stands still in a test unless it is told to go on. */
    private fun until(what: String = "", condition: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000
        while (!condition()) {
            if (System.nanoTime() > end) throw AssertionError("not reached: $what, $playback")
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
            compose.waitForIdle()
            Thread.sleep(5)
        }
    }
    private fun tap(text: String) { waitFor(hasText(text)); compose.onNodeWithText(text).performClick(); compose.waitForIdle() }
    private fun press(description: String) { waitFor(hasContentDescription(description)); compose.onNodeWithContentDescription(description).performClick(); compose.waitForIdle() }
    private fun openFolder(name: String) { compose.onNodeWithTag("tab-Files").performClick(); tap(name) }
    private val queue get() = playback.queue.map { it.path.substringAfterLast('/').removeSuffix(".wav") }
    private fun playerTitle() = compose.onNodeWithTag("player-title").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.single()?.text

    @Test // AC-13-1
    fun `a folder with music plays in the order of the folder`() {
        openFolder("Lagu")
        tap("Putar folder ini")
        until { playback.playing }
        assertEquals(listOf("01 pertama", "02 kedua", "10 kesepuluh"), queue)
        assertEquals(0, playback.index)
        waitFor(hasTestTag("player-title"))
        assertEquals("01 pertama", playerTitle())
    }

    @Test // AC-13-2
    fun `tapping a song in a folder makes the whole folder the queue`() {
        openFolder("Lagu")
        tap("02 kedua.wav")
        until { playback.playing }
        assertEquals(listOf("01 pertama", "02 kedua", "10 kesepuluh"), queue)
        assertEquals(1, playback.index)
    }

    @Test
    fun `a folder without music has no play button, one with music shows how long songs are`() {
        root.resolve("Surat").apply { mkdirs() }.resolve("a.txt").writeText("a")
        openFolder("Surat")
        waitFor(hasText("a.txt"))
        compose.onNodeWithText("Putar folder ini").assertDoesNotExist()
        compose.onNodeWithTag("tab-Files").performClick()
        tap("Lagu")
        waitFor(hasText(", 1:00", substring = true)) // as the index says
    }

    @Test // AC-13-3
    fun `the player leads back to the folder of the song`() {
        tapMusic("unduhan")
        until { playback.playing }
        openPlayer()
        tap("Diputar dari folder")
        waitFor(hasTestTag("folder-title"))
        waitFor(hasText("unduhan.wav"))
        compose.onNodeWithTag("tab-Files").assertIsSelected()
        assertTrue(playback.playing)
    }

    private fun openPlayer() {
        waitFor(SemanticsMatcher("opens the player") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Buka pemutar" })
        compose.onNode(SemanticsMatcher("opens the player") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Buka pemutar" }).performClick()
        waitFor(hasTestTag("player-title"))
    }

    private fun tapMusic(title: String) {
        compose.onNodeWithTag("tab-Music").performClick()
        tap(title)
    }

    @Test // AC-13-4
    fun `renaming the song that plays goes on playing`() {
        openFolder("Lagu")
        tap("01 pertama.wav")
        until { playback.playing }
        press("Tutup pemutar")
        compose.onNodeWithText("01 pertama.wav").performSemanticsAction(SemanticsActions.OnLongClick)
        tap("Lainnya"); tap("Ganti nama")
        compose.onNodeWithTag("name-field").performSemanticsAction(SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString("baru.wav")) }
        tap("Simpan")
        until { root.resolve("Lagu/baru.wav").exists() }
        until { queue.first() == "baru" }
        assertTrue(playback.playing)
        assertEquals(0, playback.index)
    }

    @Test // AC-13-5
    fun `deleting the song that plays goes on with the next one`() {
        openFolder("Lagu")
        tap("01 pertama.wav")
        until { playback.playing }
        press("Tutup pemutar")
        compose.onNodeWithText("01 pertama.wav").performSemanticsAction(SemanticsActions.OnLongClick)
        tap("Hapus")
        until { queue == listOf("02 kedua", "10 kesepuluh") }
        until { playback.playing && playback.current?.title == "02 kedua" }
    }

    @Test // AC-13-6
    fun `a file from another app plays at once`() {
        val file = root.resolve("Download/unduhan.wav")
        compose.activityRule.scenario.onActivity { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, Intent(Intent.ACTION_VIEW).setDataAndType(Uri.fromFile(file), "audio/x-wav")) }
        until { playback.playing }
        assertEquals(listOf("unduhan"), queue)
        waitFor(hasTestTag("player-title"))
    }

    @Test // AC-02-7
    fun `home counts the songs, plays them all and remembers the last one`() {
        compose.onNodeWithTag("tab-Music").performClick()
        waitFor(hasTestTag("songs"))
        compose.onNodeWithTag("tab-Home").performClick()
        waitFor(hasText("Belum ada yang diputar"))
        waitFor(hasContentDescription("Acak semua"))
        compose.onNodeWithContentDescription("Acak semua").performSemanticsAction(SemanticsActions.OnClick)
        until { playback.playing }
        assertTrue(queue.containsAll(listOf("01 pertama", "02 kedua", "10 kesepuluh")))
        // The card and the little player both show what is heard, and both can stop it.
        val song = queue[playback.index]
        until { compose.onAllNodesWithText(song).fetchSemanticsNodes().size == 2 }
        val before = queue
        compose.onAllNodes(hasContentDescription("Jeda")).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        until { !playback.playing }
        compose.onAllNodes(hasContentDescription("Putar")).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        until { playback.playing }
        assertEquals("it goes on, it does not start a new queue", before, queue)
        // A song that is only waiting in the player was never heard, and still it is the one that both name.
        compose.onAllNodes(hasContentDescription("Jeda")).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        until { !playback.playing }
        compose.onAllNodes(hasContentDescription("Lagu berikutnya")).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        until { queue[playback.index] != song }
        until { compose.onAllNodesWithText(queue[playback.index]).fetchSemanticsNodes().size == 2 }
    }

    @Test
    fun `the library shows new songs, albums and artists`() { // AC-10-1
        compose.onNodeWithTag("tab-Music").performClick()
        waitFor(hasText("unduhan"))
        tap("Album"); tap("Garam")
        waitFor(hasText("2 lagu, 2 menit"))
        tap("02 kedua")
        until { playback.playing }
        assertEquals(listOf("01 pertama", "02 kedua"), queue)
    }

    @Test
    fun `playing next, liking and an unplayable file`() {
        root.resolve("Lagu/01 rusak.wav").writeText("bukan lagu")
        tapMusic("10 kesepuluh")
        until { playback.playing }
        compose.onNodeWithText("unduhan").performSemanticsAction(SemanticsActions.OnLongClick)
        tap("Putar setelah ini")
        until { queue[playback.index + 1] == "unduhan" }
        compose.onNodeWithTag("tab-Files").performClick()
        tap("Lagu"); tap("01 rusak.wav")
        waitFor(hasText("01 rusak tidak bisa diputar."))
        until { playback.playing && playback.index == 2 }
    }

    private fun hold(text: String) { waitFor(hasText(text)); compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnLongClick); compose.waitForIdle() }
    private fun typeName(name: String) {
        waitFor(hasTestTag("name-field"))
        compose.onNodeWithTag("name-field").performSemanticsAction(SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString(name)) }
    }
    private fun act(row: String, action: String) {
        val node = compose.onNode(hasText(row) and SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)).fetchSemanticsNode()
        compose.runOnUiThread { node.config[SemanticsActions.CustomActions].first { it.label == action }.action() }
        compose.waitForIdle()
    }

    @Test // AC-14-1
    fun `a playlist from a folder, put in order, played, renamed and deleted`() {
        compose.onNodeWithTag("tab-Files").performClick()
        hold("Lagu")
        tap("Lainnya"); tap("Tambah ke playlist")
        typeName("Lari pagi"); tap("Buat")
        waitFor(hasText("3 lagu masuk ke Lari pagi"))

        compose.onNodeWithTag("tab-Music").performClick()
        tap("Playlist"); tap("Lari pagi")
        waitFor(hasText("3 lagu, 3 menit"))
        act("10 kesepuluh", "Pindahkan ke atas")
        act("01 pertama", "Keluarkan dari playlist")
        waitFor(hasText("2 lagu, 2 menit"))
        tap("Putar")
        until { playback.playing }
        assertEquals(listOf("10 kesepuluh", "02 kedua"), queue)

        press("Menu playlist"); tap("Ganti nama")
        typeName("Lari sore"); tap("Simpan")
        waitFor(hasText("Lari sore"))
        press("Menu playlist"); tap("Hapus playlist")
        waitFor(hasText("Hapus Lari sore?"))
        compose.onNodeWithText("Hapus playlist").performClick()
        waitFor(hasText("Playlist Lari sore dihapus"))
        waitFor(hasText("Buat playlist"))
        compose.onNodeWithText("Lari sore").assertDoesNotExist()
        assertTrue(root.resolve("Lagu/02 kedua.wav").exists())
    }

    @Test
    fun `a song goes into a playlist once, names are not used twice`() {
        compose.onNodeWithTag("tab-Music").performClick()
        tap("Playlist"); tap("Buat playlist")
        tap("Buat")
        waitFor(hasText("Isi namanya dulu."))
        typeName("Pagi"); tap("Buat")
        tap("Lagu"); hold("unduhan"); tap("Tambah ke playlist"); tap("Pagi")
        waitFor(hasText("1 lagu masuk ke Pagi"))
        hold("unduhan"); tap("Tambah ke playlist"); tap("Pagi")
        waitFor(hasText("Sudah ada di Pagi"))
        hold("02 kedua"); tap("Tambah ke playlist"); tap("Buat playlist")
        typeName("pagi"); tap("Buat")
        waitFor(hasText("Sudah ada playlist dengan nama ini."))
    }

    @Test
    fun `liked and most played songs collect themselves`() {
        compose.onNodeWithTag("tab-Music").performClick()
        tap("Playlist"); tap("Disukai")
        waitFor(hasText("Belum ada lagu yang disukai"))
        press("Kembali"); tap("Lagu")
        hold("unduhan"); tap("Tandai suka")
        tap("02 kedua")
        until { playback.playing }
        tap("Playlist"); tap("Disukai")
        waitFor(hasText("unduhan"))
        press("Kembali"); tap("Paling sering diputar")
        waitFor(hasText("02 kedua") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
    }

    @Test // AC-15-1, AC-15-2
    fun `lyrics beside the song follow it, without them the player says where they go`() {
        root.resolve("Lagu/01 pertama.lrc").writeText("[00:00.00]baris satu\n[59:00.00]baris jauh")
        openFolder("Lagu")
        tap("01 pertama.wav")
        until { playback.playing }
        press("Lirik")
        waitFor(hasText("baris satu") and isSelected())
        tap("baris jauh")
        until { container.playback.positionMs() >= 59 * 60_000 }
        waitFor(hasText("baris jauh") and isSelected())
        press("Lagu berikutnya")
        waitFor(hasText("Taruh file 02 kedua.lrc di folder yang sama", substring = true))
        press("Lirik")
        waitForNo(hasText("Belum ada lirik"))
    }

    @Test // AC-16-1
    fun `the sleep timer is chosen in the player and can be switched off`() {
        tapMusic("unduhan")
        until { playback.playing }
        openPlayer()
        press("Pengatur waktu tidur")
        for (choice in listOf("15 menit", "30 menit", "45 menit", "60 menit", "Akhir lagu ini")) waitFor(hasText(choice))
        tap("30 menit")
        waitFor(hasText("Musik dijeda dalam 30 menit"))
        assertEquals(SleepAfter.Minutes30, container.sleepTimer.state.value?.after)
        waitFor(hasContentDescription("Pengatur waktu tidur") and SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Aktif"))
        press("Pengatur waktu tidur")
        waitFor(hasText("Musik dijeda 30 menit lagi"))
        tap("Matikan pengatur waktu")
        until { container.sleepTimer.state.value == null }
    }
}
