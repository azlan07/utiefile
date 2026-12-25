package id.rak.app.playback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SleepTimerTest {
    private class FakePlayer(private val scope: TestScope) : Sleeper {
        var endsAt: Long? = null
        var pausedAt: Long? = null
        val volumes = mutableListOf<Float>()
        override var volume = 1f
            set(value) { field = value; volumes += value }
        override var stopAtEnd = false
        override val untilEnd get() = endsAt?.let { it - scope.currentTime }
        override fun pause() { pausedAt = scope.currentTime }
    }

    private fun timer(test: suspend TestScope.(SleepTimer, FakePlayer) -> Unit) = runTest {
        val player = FakePlayer(this)
        val timer = SleepTimer(backgroundScope) { currentTime }
        timer.sleeper = player
        test(timer, player)
    }

    private fun minutes(count: Int) = count * 60_000L

    @Test // AC-16-1
    fun `after the time the music fades for five seconds and pauses`() = timer { timer, player ->
        timer.start(SleepAfter.Minutes15)
        runCurrent()
        assertEquals(minutes(15), timer.state.value!!.endsAt)
        advanceTimeBy(minutes(15) - 1)
        assertTrue(player.volumes.isEmpty())
        advanceTimeBy(2_500)
        assertEquals(0.5f, player.volume, 0.05f)
        assertNull(player.pausedAt)
        advanceTimeBy(2_700)
        assertEquals(minutes(15) + 5_000, player.pausedAt!!)
        assertEquals("ready for the next time", 1f, player.volume)
        assertTrue("only ever quieter until the pause", player.volumes.dropLast(1).zipWithNext().all { (a, b) -> b <= a })
        assertNull(timer.state.value)
    }

    @Test // AC-16-1
    fun `at the end of the song the last five seconds fade`() = timer { timer, player ->
        player.endsAt = 100_000
        timer.start(SleepAfter.Song)
        runCurrent()
        assertTrue(player.stopAtEnd)
        advanceTimeBy(94_900)
        assertEquals(1f, player.volume)
        advanceTimeBy(2_700)
        assertEquals(0.5f, player.volume, 0.05f)
        advanceTimeBy(2_400)
        timer.onStoppedAtEnd()
        runCurrent()
        assertNull(timer.state.value)
        assertFalse(player.stopAtEnd)
        assertEquals(1f, player.volume)
    }

    @Test
    fun `skipping to another song while fading brings the sound back`() = timer { timer, player ->
        player.endsAt = 6_000
        timer.start(SleepAfter.Song)
        advanceTimeBy(4_000)
        assertTrue(player.volume < 0.6f)
        player.endsAt = 300_000
        advanceTimeBy(1_100)
        assertEquals(1f, player.volume)
        assertNotNull(timer.state.value)
    }

    @Test
    fun `switching it off or choosing again while fading brings the sound back`() = timer { timer, player ->
        timer.start(SleepAfter.Minutes15)
        advanceTimeBy(minutes(15) + 3_000)
        assertTrue(player.volume < 0.6f)
        timer.cancel()
        runCurrent()
        assertEquals(1f, player.volume)
        assertNull(timer.state.value)
        advanceTimeBy(minutes(60))
        assertNull(player.pausedAt)

        timer.start(SleepAfter.Minutes15)
        timer.start(SleepAfter.Minutes30)
        advanceTimeBy(minutes(29))
        assertNull(player.pausedAt)
        advanceTimeBy(minutes(1) + 5_200)
        assertNotNull(player.pausedAt)
    }

    @Test
    fun `without a player there is nothing to switch off`() = timer { timer, _ ->
        timer.start(SleepAfter.Minutes15)
        timer.sleeper = null
        runCurrent()
        assertNull(timer.state.value)
    }
}
