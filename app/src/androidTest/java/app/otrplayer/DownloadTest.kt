package app.otrplayer

import android.system.ErrnoException
import android.system.OsConstants
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSink
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.otrplayer.data.EpisodeDetails
import app.otrplayer.data.Progress
import app.otrplayer.data.Recording
import app.otrplayer.downloads.DownloadFailure
import app.otrplayer.downloads.DownloadItem
import app.otrplayer.downloads.DownloadStatus
import app.otrplayer.downloads.downloadFailure
import app.otrplayer.playback.PlayRequest
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class DownloadTest {
    private lateinit var activity: ActivityScenario<MainActivity>

    @Before fun reset() {
        activity = ActivityScenario.launch(MainActivity::class.java)
        resetApp()
    }

    @After fun close() = activity.close()

    private fun item(id: String): DownloadItem? = downloads.items.value[id]
    private fun of(key: String) = library { catalog { episode(key)!!.details to recordings(key).first() } }

    private fun download(episode: Pair<EpisodeDetails, Recording>) {
        onMain { app.downloads.add(listOf(episode)) }
        waitFor("the download") { item(episode.second.id)?.status == DownloadStatus.COMPLETED }
    }

    private fun play(request: PlayRequest) {
        onMain { app.player.play(request) }
        waitFor("playback") {
            app.player.nowPlaying.value.let { it?.episodeKey == request.episodeKey && it.playing && !it.loading } && onMain { app.player.positionMs } > 0
        }
    }

    @Test fun aDownloadedEpisodePlaysOffline() {
        val episode = of("a1")
        download(episode)
        assertEquals(episode.second.size, item(episode.second.id)!!.bytes)
        AudioServer.offline = true
        play(PlayRequest("a1"))
        onMain { app.player.seekTo(140_000) }
        waitFor("the end of the file") { onMain { app.player.positionMs } > 141_000 }
        assertNull(app.playbackProblem.value)
    }

    @Test fun deletingKeepsHistoryAndFavorites() {
        val (details, recording) = of("a1")
        library { saveProgress(details, Progress.At(60_000)); setFavorite(details, true) }
        download(details to recording)
        onMain { app.downloads.remove(recording.id) }
        waitFor("removal") { item(recording.id) == null }
        library {
            assertEquals(60_000, currentState("a1")!!.positionMs)
            assertTrue(isFavoriteEpisode("a1").first())
        }
        play(PlayRequest("a1")) // streams again
    }

    @Test fun deletingSeveralLeavesTheOthers() {
        val first = of("a1")
        val second = of("a6")
        val failing = of("b2").second.id
        val unfinished = of("a4")
        library { saveProgress(first.first, Progress.At(60_000)); setFavorite(first.first, true) }
        download(first)
        download(second)
        onMain { app.downloads.add(listOf(of("b2"))) }
        waitFor("the failure") { item(failing)?.status == DownloadStatus.FAILED }
        AudioServer.offline = true
        onMain { app.downloads.add(listOf(unfinished)) }
        waitFor("the start") { item(unfinished.second.id)?.status == DownloadStatus.DOWNLOADING }

        onMain { app.downloads.remove(listOf(first.second.id, second.second.id)) }
        waitFor("removal") { item(first.second.id) == null && item(second.second.id) == null }
        AudioServer.offline = false
        waitFor("the download") { item(unfinished.second.id)?.status == DownloadStatus.COMPLETED }
        assertEquals(DownloadStatus.FAILED, item(failing)?.status)
        assertEquals(setOf(failing, unfinished.second.id), downloads.items.value.keys)
        library {
            assertEquals(60_000, currentState("a1")!!.positionMs)
            assertTrue(isFavoriteEpisode("a1").first())
        }
    }

    @Test fun aRecordingNoLongerInTheCatalogStillPlays() {
        val gone = EpisodeDetails("gone", "a", "The Alpha Hour", "Old Title", "1950-02-02", 9)
        val recording = Recording("old-set", "gone-150s.wav", 150_000, 1_200_044)
        download(gone to recording)
        val changed = of("a1").first to Recording("old-set", "replaced-150s.wav", 150_000, 1_200_044)
        download(changed)
        AudioServer.offline = true
        play(PlayRequest("gone", recording.id))
        assertEquals("Old Title", app.player.nowPlaying.value!!.title)
        onMain { app.player.pause() }
        waitFor("the record") { library { app.progress.flush(); currentState("gone") } != null }
        assertEquals(gone, library { currentState("gone") }!!.details)
        play(PlayRequest("a1", changed.second.id))
        assertEquals(changed.second.id, app.player.nowPlaying.value!!.recordingId)
    }

    @Test fun aMissingFileFailsAndCanBeRemoved() {
        val episode = of("b2")
        onMain { app.downloads.add(listOf(episode)) }
        waitFor("the failure") { item(episode.second.id)?.status == DownloadStatus.FAILED }
        assertEquals(DownloadFailure.GONE, item(episode.second.id)!!.failure)
        assertTrue(library { currentState("b2") } == null)
    }

    @Test fun aDroppedConnectionIsRetried() {
        val episode = of("a4")
        AudioServer.offline = true
        onMain { app.downloads.add(listOf(episode)) }
        waitFor("the start") { item(episode.second.id)?.status == DownloadStatus.DOWNLOADING }
        Thread.sleep(2_000)
        assertEquals(DownloadStatus.DOWNLOADING, item(episode.second.id)!!.status)
        AudioServer.offline = false
        waitFor("the download") { item(episode.second.id)?.status == DownloadStatus.COMPLETED }
    }

    @Test fun lowStorageIsRecognized() {
        val full = IOException("write failed", ErrnoException("write", OsConstants.ENOSPC))
        assertEquals(DownloadFailure.STORAGE, downloadFailure(IOException(full)))
        // What a full emulator really reported
        val noFolder = CacheDataSink.CacheDataSinkException(Cache.CacheException("Failed to create cache directory"))
        assertEquals(DownloadFailure.STORAGE, downloadFailure(noFolder))
        assertEquals(DownloadFailure.CONNECTION, downloadFailure(IOException("reset")))
        assertEquals(DownloadFailure.CONNECTION, downloadFailure(null))
    }
}
