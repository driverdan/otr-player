package app.otrplayer

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.otrplayer.data.EpisodeState
import app.otrplayer.data.Recording
import app.otrplayer.playback.NowPlaying
import app.otrplayer.playback.PlayRequest
import app.otrplayer.playback.PlaybackProblem
import app.otrplayer.playback.SleepTimer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Plays real (silent) audio through the playback service. */
@RunWith(AndroidJUnit4::class)
class PlaybackTest {
    private val player get() = app.player
    private val now: NowPlaying? get() = player.nowPlaying.value
    private val position get() = onMain { player.positionMs }
    private fun state(key: String): EpisodeState? = runBlocking { app.progress.flush(); app.library.currentState(key) }
    private fun heard(key: String) = state(key)?.heard == true

    @Before fun reset() {
        onMain { player.connect() }
        resetApp()
    }

    private fun play(key: String, request: PlayRequest = PlayRequest(key)) {
        onMain { player.play(request) }
        waitFor("$key to play") { now?.episodeKey == key && now!!.playing && !now!!.loading && position > 0 }
    }

    private fun seek(ms: Long) = onMain { player.seekTo(ms) }
    private fun waitForEpisode(key: String) = waitFor("$key to start") { now?.episodeKey == key && now!!.playing && !now!!.loading }
    private fun waitForNeighbours(previous: Boolean, next: Boolean) =
        waitFor("neighbours") { now?.hasPrevious == previous && now?.hasNext == next }

    @Test fun eachEpisodeKeepsItsPosition() {
        play("a1"); seek(60_000)
        play("a4"); seek(30_000)
        waitFor("the seek") { position >= 30_000 }
        assertTrue(state("a1")!!.positionMs in 60_000..64_000)
        play("a1")
        assertTrue("resumed at $position", position in 60_000..66_000)
        assertTrue(state("a4")!!.positionMs in 30_000..34_000)
    }

    @Test fun stoppingThePlayerKeepsThePosition() {
        play("a4"); seek(30_000)
        waitFor("the seek") { position >= 30_000 }
        onMain { player.stop() }
        waitFor("the player to stop") { now == null }
        play("a1")
        assertTrue(state("a4")!!.positionMs in 30_000..34_000)
    }

    @Test fun positionIsSavedWhilePlaying() {
        play("a1"); seek(40_000)
        waitFor("a periodic save", 15) { (state("a1")?.positionMs ?: 0) > 45_000 }
    }

    private fun firstStarted() = library { history().first() }.started.firstOrNull()?.state?.details?.episodeKey

    @Test fun aNewEpisodeIsSoonListedAsStarted() {
        play("a1")
        waitFor("a1 to be listed", 3) { firstStarted() == "a1" }
        assertTrue(now!!.playing)
        waitForNeighbours(previous = false, next = true)
        seek(148_500)
        waitForEpisode("a4") // follows without a pause
        waitFor("a4 to be listed", 3) { firstStarted() == "a4" }
        assertTrue(now!!.playing)
    }

    @Test fun continuesPastGapsAndMarksHeard() {
        play("a1"); waitForNeighbours(previous = false, next = true)
        seek(148_500)
        waitForEpisode("a4") // a2 and a3 have no audio
        assertTrue(heard("a1"))
        assertEquals(0, state("a1")!!.positionMs)
        waitForNeighbours(previous = true, next = true)
        seek(138_000 + 10_500)
        waitForEpisode("a5")
        assertTrue(heard("a4"))
        assertFalse(heard("a5"))
    }

    @Test fun aNewEpisodeResumesWhereItWasLeft() {
        play("a4"); seek(70_000); waitFor("seek") { position >= 70_000 }
        play("a1"); waitForNeighbours(previous = false, next = true)
        seek(148_500)
        waitForEpisode("a4")
        waitFor("the saved position") { position >= 70_000 }
    }

    @Test fun stopsAfterTheLastEpisode() {
        play("a6"); waitForNeighbours(previous = true, next = false)
        seek(148_500)
        waitFor("the end") { !now!!.playing }
        assertEquals("a6", now!!.episodeKey)
        assertTrue(heard("a6"))
    }

    @Test fun continuingCanBeTurnedOff() {
        runBlocking { app.settings.setContinuousPlay(false) }
        play("a1"); waitForNeighbours(previous = false, next = true)
        seek(148_500)
        waitFor("the end") { !now!!.playing }
        Thread.sleep(1500)
        assertEquals("a1", now!!.episodeKey)
        assertTrue(heard("a1"))
        assertNull(state("a4"))
    }

    @Test fun anUnreachableNextEpisodeStopsWithoutSkipping() {
        play("b1"); waitForNeighbours(previous = false, next = true)
        AudioServer.offline = true
        seek(148_500)
        waitFor("a problem", 40) { app.playbackProblem.value != null }
        assertEquals(PlaybackProblem.CONNECTION, app.playbackProblem.value)
        assertTrue(now!!.episodeKey != "b3")
        assertTrue(heard("b1"))
        assertFalse(heard("b2"))
        assertNull("b2 never played, so it is not in the history", state("b2"))
    }

    @Test fun aMissingFileIsReportedAndNotSkipped() {
        onMain { player.play(PlayRequest("b2")) }
        waitFor("a problem") { app.playbackProblem.value != null }
        assertEquals(PlaybackProblem.GONE, app.playbackProblem.value)
        assertEquals("b2", now!!.episodeKey)
        assertFalse(now!!.playing)
        assertNull(state("b2"))
    }

    @Test fun aLostConnectionKeepsThePositionAndCanBeRetried() {
        play("d2"); seek(20_000); waitFor("seek") { position >= 20_000 && !now!!.loading }
        AudioServer.offline = true
        onMain { player.pause() }
        seek(800_000) // beyond what is buffered
        onMain { player.togglePlaying() }
        waitFor("a problem", 40) { app.playbackProblem.value == PlaybackProblem.CONNECTION }
        assertEquals("d2", now!!.episodeKey)
        assertFalse(heard("d2"))
        assertTrue(state("d2")!!.positionMs in 799_000..802_000)
        AudioServer.offline = false
        onMain { player.retry() }
        waitForEpisode("d2")
        assertNull(app.playbackProblem.value)
        assertTrue(position >= 799_000)
    }

    @Test fun choosingARecordingStartsItOverAndIsRemembered() {
        play("a4"); seek(50_000); waitFor("seek") { position >= 50_000 }
        assertEquals("set-a/four a-150s.wav", now!!.recordingId)
        val second = Recording("set-a", "four #2-140s.wav", null, 1)
        library { setRecording(catalog { episode("a4")!!.details }, second) }
        onMain { player.play(PlayRequest("a4", second.id, fromStart = true)) }
        waitFor("the other recording") { now!!.recordingId == second.id && now!!.playing && !now!!.loading }
        assertTrue("started at $position", position < 10_000)
        play("a1")
        play("a4")
        assertEquals(second.id, now!!.recordingId)
    }

    @Test fun aChosenRecordingThatIsGoneFallsBackToTheDefault() {
        library { setRecording(catalog { episode("a4")!!.details }, Recording("set-a", "removed-10s.wav", null, 1)) }
        play("a4")
        assertEquals("set-a/four a-150s.wav", now!!.recordingId)
    }

    @Test fun stoppingNearTheEndCountsAsHeardAndReplaysFromTheStart() {
        play("a1"); seek(130_000); waitFor("seek") { position >= 130_000 }
        onMain { player.pause() }
        waitFor("heard") { heard("a1") }
        play("a4"); play("a1")
        assertTrue("replayed from $position", position < 10_000)
        assertTrue(heard("a1"))
        seek(70_000); waitFor("seek") { position >= 70_000 }
        play("a4"); play("a1")
        assertTrue("resumed at $position", position >= 70_000)
        assertTrue(heard("a1"))
    }

    @Test fun aShortRecordingCountsOnlyAtItsEnd() {
        play("a5"); seek(35_000); waitFor("seek") { position >= 35_000 }
        onMain { player.pause() }
        waitFor("pause") { !now!!.playing }
        assertFalse(heard("a5"))
        onMain { player.togglePlaying() }
        seek(48_500)
        waitForEpisode("a6")
        assertTrue(heard("a5"))
    }

    @Test fun theSleepTimerPausesAndSaves() {
        play("a1"); seek(50_000)
        app.sleepTimer.startMs(2_000)
        waitFor("the pause") { !now!!.playing }
        assertEquals(SleepTimer.State.Off, app.sleepTimer.state.value)
        assertEquals("a1", now!!.episodeKey)
        assertTrue(state("a1")!!.positionMs in 50_000..55_000)
    }

    @Test fun aSleepTimerThatRanOutWhilePausedDoesNotStopPlayback() {
        play("a1")
        app.sleepTimer.startMs(600_000)
        onMain { player.pause() }
        waitFor("pause") { !now!!.playing }
        clockAheadMs = 3_600_000
        onMain { player.togglePlaying() }
        waitFor("playing") { now!!.playing }
        Thread.sleep(6_000)
        assertTrue(now!!.playing)
        assertEquals(SleepTimer.State.Off, app.sleepTimer.state.value)
    }

    @Test fun leavingNearTheEndCountsAsHeardWithoutAListedLength() {
        play("d3"); waitForNeighbours(previous = true, next = true)
        seek(130_000); waitFor("the seek") { position >= 130_000 && !now!!.loading }
        onMain { player.next() }
        waitForEpisode("d4")
        assertTrue(heard("d3"))
        assertEquals(0, state("d3")!!.positionMs)
    }

    @Test fun aCancelledSleepTimerDoesNothing() {
        play("a1")
        app.sleepTimer.startMs(1_500)
        app.sleepTimer.cancel()
        Thread.sleep(2_500)
        assertTrue(now!!.playing)
    }

    @Test fun theSleepTimerCanWaitForTheEndOfTheEpisode() {
        play("a1"); waitForNeighbours(previous = false, next = true)
        app.sleepTimer.stopAtEndOfEpisode()
        Thread.sleep(300)
        seek(148_500)
        waitFor("the end") { !now!!.playing }
        Thread.sleep(1_000)
        assertEquals("a1", now!!.episodeKey)
        assertTrue(heard("a1"))
        assertNull(state("a4"))
        assertEquals(SleepTimer.State.Off, app.sleepTimer.state.value)
    }

    @Test fun speedCarriesOverToTheNextEpisode() {
        runBlocking { app.settings.setSpeed(2f) }
        play("a1"); play("a4")
        val before = position
        Thread.sleep(3_000)
        assertTrue("advanced ${position - before}", position - before in 5_000..7_500)
    }

    @Test fun previousAndNextMoveBetweenPlayableEpisodes() {
        play("a4"); waitForNeighbours(previous = true, next = true)
        onMain { player.next() }; waitForEpisode("a5")
        waitForNeighbours(previous = true, next = true)
        onMain { player.previous() }; waitForEpisode("a4")
        waitForNeighbours(previous = true, next = true)
        onMain { player.previous() }; waitForEpisode("a1")
    }
}
