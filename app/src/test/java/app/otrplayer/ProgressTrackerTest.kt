package app.otrplayer

import app.otrplayer.data.EpisodeDetails
import app.otrplayer.data.Progress
import app.otrplayer.playback.ProgressTracker
import app.otrplayer.playback.countsAsHeard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressTrackerTest {
    private val saved = mutableListOf<Pair<String, Progress>>()
    private val tracker = ProgressTracker { episode, progress -> saved += episode.episodeKey to progress }
    private fun episode(key: String) = EpisodeDetails(key, "s", "Show", null, "xxxx-xx-xx", null)
    private val halfHour = 30 * 60_000L

    @Test fun `the last 30 seconds count as heard`() {
        assertTrue(countsAsHeard(halfHour - 20_000, halfHour))
        assertTrue(countsAsHeard(halfHour - 30_000, halfHour))
        assertFalse(countsAsHeard(halfHour - 30_001, halfHour))
    }

    @Test fun `short recordings count only at their end`() {
        assertFalse(countsAsHeard(25_000, 50_000))
        assertFalse(countsAsHeard(49_000, 50_000))
        assertTrue(countsAsHeard(50_000, 50_000))
        assertFalse(countsAsHeard(119_998, 119_999))
        assertTrue(countsAsHeard(90_000, 120_000))
    }

    @Test fun `an unknown duration counts only when playback ends`() {
        assertFalse(countsAsHeard(halfHour * 3, null))
        tracker.start(episode("a")); tracker.playing()
        tracker.at(halfHour, null)
        tracker.ended()
        assertEquals(listOf("a" to Progress.At(halfHour), "a" to Progress.Heard), saved)
    }

    @Test fun `nothing is saved for an episode that never played`() {
        tracker.start(episode("a"))
        tracker.at(0, halfHour)
        tracker.ended()
        assertTrue(saved.isEmpty())
    }

    @Test fun `a position at the end is not saved after the episode ends`() {
        tracker.start(episode("a")); tracker.playing()
        tracker.ended()
        tracker.at(50_000, 50_001)
        assertEquals(listOf("a" to Progress.Heard), saved)
    }

    @Test fun `seeking back after the end saves positions again`() {
        tracker.start(episode("a")); tracker.playing()
        tracker.ended()
        tracker.sought()
        tracker.at(5_000, 50_000)
        assertEquals("a" to Progress.At(5_000), saved.last())
    }

    @Test fun `each episode is tracked on its own`() {
        tracker.start(episode("a")); tracker.playing(); tracker.ended()
        tracker.start(episode("b")); tracker.playing(); tracker.at(1_000, halfHour)
        assertEquals(listOf("a" to Progress.Heard, "b" to Progress.At(1_000)), saved)
    }
}
