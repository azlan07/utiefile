package id.rak.app.ui.music

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import id.rak.app.MusicSamples
import id.rak.app.ui.theme.RakTheme
import id.rak.app.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp")
class PlaylistScreenTest {
    @get:Rule val compose = createComposeRule()

    private var list by mutableStateOf(SongList(ListKind.Own, MusicSamples.songs, 1, "Perjalanan malam"))
    private val titles get() = list.songs.map { it.title }

    @Before
    fun show() {
        MusicSamples.withoutPictures()
        compose.setContent { RakTheme(ThemeMode.Light) { PlaylistScreen(list, null, MusicActions(), PlaylistActions(reorder = { list = list.copy(songs = it) })) } }
        compose.waitForIdle()
    }

    private fun drag(title: String, rows: Float) {
        val handle = compose.onNodeWithTag("handle-$title", useUnmergedTree = true)
        val height = handle.fetchSemanticsNode().boundsInRoot.height * 66f / 48f
        handle.performTouchInput {
            down(center)
            moveBy(Offset(0f, if (rows > 0) viewConfiguration.touchSlop + 1 else -viewConfiguration.touchSlop - 1))
            repeat(20) { moveBy(Offset(0f, height * rows / 20), 16) }
            up()
        }
        compose.waitForIdle()
    }

    @Test // AC-14-1
    fun `dragging the handle changes the order below the heading`() {
        drag("Stasiun Terakhir", 2f)
        assertEquals(listOf("Ombak Kecil", "Kaset Biru", "Stasiun Terakhir"), titles.take(3))
        drag("Kaset Biru", -3f) // the heading above is no place for a song
        assertEquals(listOf("Kaset Biru", "Ombak Kecil", "Stasiun Terakhir"), titles.take(3))
    }
}
