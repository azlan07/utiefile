package id.rak.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import id.rak.app.MusicSamples
import id.rak.app.data.music.parseLrc
import id.rak.app.playback.Repeat
import id.rak.app.playback.SleepAfter
import id.rak.app.ui.components.Artwork
import id.rak.app.ui.screens.assertAccessible
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakTheme
import id.rak.app.ui.theme.ThemeMode
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-320dpi")
class PlayerScreenshotTest {
    @get:Rule val compose = createComposeRule()

    @Before fun noPictures() = MusicSamples.withoutPictures()

    private fun capture(name: String, state: PlayerUiState = playerState(), progress: Float = 1f, lyrics: LyricsState? = null) {
        compose.setContent {
            RakTheme(ThemeMode.Light) {
                val sheet = rememberPlayerSheet()
                sheet.dockTop = 1420f
                sheet.miniCover = Offset(32f, 1452f)
                sheet.peek(progress)
                Column(Modifier.fillMaxSize().background(LocalRakColors.current.ground)) { }
                PlayerOverlay(state, sheet, PlayerPosition().apply { played = 0.38f }, PlayerActions(), lyrics)
            }
        }
        compose.assertAccessible(name)
        compose.onNode(isRoot()).captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun player() = capture("player")

    @Test fun paused() = capture("player_paused", playerState(1).copy(playing = false, repeat = Repeat.One, shuffled = true, samples = FloatArray(0)))

    @Test fun halfway() = capture("player_halfway", progress = 0.5f)

    @Test @Config(qualifiers = "w360dp-h640dp-320dpi") fun small() = capture("player_small")

    @Test @Config(qualifiers = "w800dp-h360dp-land-320dpi") fun landscape() = capture("player_landscape")

    @Test fun largeText() { RuntimeEnvironment.setFontScale(2f); capture("player_font200", playerState(6)) }

    private val words = LyricsState.Ready(
        parseLrc((0..11).joinToString("\n") { "[0:${"%02d".format(it * 12)}]" + listOf("Lampu kota menyala satu-satu", "Kereta terakhir belum juga datang", "Kita duduk berdua di peron tiga, menghitung waktu yang lewat", "")[it % 4] })!!,
    )

    @Test fun lyrics() = capture("lyrics", lyrics = words)

    @Test fun lyricsLargeText() { RuntimeEnvironment.setFontScale(2f); capture("lyrics_font200", lyrics = words) }

    @Test fun lyricsMissing() = capture("lyrics_missing", playerState(2).copy(sleeping = true), lyrics = LyricsState.Missing("Kaset Biru.lrc"))

    @Test @Config(qualifiers = "w360dp-h640dp-320dpi") fun lyricsSmall() = capture("lyrics_small", lyrics = words)

    private fun sleep(name: String, active: SleepAfter?) {
        compose.setContent { RakTheme(ThemeMode.Light) { SleepSheet(active, { 11 * 60_000L + 4_000 }, {}, {}, {}) } }
        compose.mainClock.advanceTimeBy(1_000)
        compose.assertAccessible(name)
        captureScreenRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun sleepOff() = sleep("sleep", null)

    @Test fun sleepOn() = sleep("sleep_on", SleepAfter.Minutes30)

    @Test fun queue() {
        compose.setContent { RakTheme(ThemeMode.Light) { QueueSheet(playerState(), {}, { _, _ -> }, {}, {}) } }
        compose.waitForIdle()
        compose.assertAccessible("queue")
        captureScreenRoboImage("src/test/screenshots/queue.png")
    }
}

internal fun playerState(index: Int = 0, count: Int = 7): PlayerUiState {
    val queue = MusicSamples.songs.take(count).map { PlayerSong("id${it.id}", it.path, it.title, it.artist, it.album, it.durationMs, it) }
    return PlayerUiState(queue, index, playing = true, queue[index].durationMs, shuffled = false, Repeat.Off, Artwork.of(queue[index].album ?: "").colors, MusicSamples.samples)
}
