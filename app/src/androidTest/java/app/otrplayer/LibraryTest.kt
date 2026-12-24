package app.otrplayer

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.otrplayer.data.Backup
import app.otrplayer.data.EpisodeDetails
import app.otrplayer.data.Progress
import app.otrplayer.data.Recording
import app.otrplayer.data.Settings
import app.otrplayer.data.SettingsStore
import app.otrplayer.data.Show
import app.otrplayer.data.UserData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class LibraryTest {
    /** Same details as nothing in the catalog, as if an update had removed or renamed it. */
    private val gone = EpisodeDetails("gone", "a", "The Alpha Hour", "Old Title", "1950-02-02", 9)
    private fun details(key: String) = library { catalog { episode(key)!!.details } }

    @Before fun reset() = resetApp()

    @Test fun progressIsStoredAndHeardClearsPosition() = library {
        saveProgress(details("a1"), Progress.At(600_000))
        assertTrue(currentState("a1")!!.started)
        saveProgress(details("a1"), Progress.Heard)
        currentState("a1")!!.let { assertTrue(it.heard); assertEquals(0, it.positionMs) }
        saveProgress(details("a1"), Progress.At(5_000))
        currentState("a1")!!.let { assertTrue(it.heard); assertEquals(5_000, it.positionMs); assertFalse(it.started) }
        setHeard(details("a1"), false)
        currentState("a1")!!.let { assertFalse(it.heard); assertEquals(0, it.positionMs) }
    }

    @Test fun favoritesOfShowsAndEpisodesAreIndependent() = library {
        val show = catalog { show("a")!! }
        setFavorite(show, true)
        assertTrue(isFavoriteShow("a").first())
        assertFalse(isFavoriteEpisode("a1").first())
        setFavorite(details("a1"), true)
        setFavorite(show, false)
        assertFalse(isFavoriteShow("a").first())
        assertTrue(isFavoriteEpisode("a1").first())
    }

    @Test fun recordsMissingFromTheCatalogAreKept() = library {
        saveProgress(details("a1"), Progress.At(1_000))
        saveProgress(gone, Progress.At(2_000))
        setHeard(gone.copy(episodeKey = "gone2"), true)
        setHeard(details("a2"), true)
        setFavorite(Show(0, "oldshow", "Old Show", 0, 0), true)
        setFavorite(gone, true)
        val history = history().first()
        assertEquals(setOf("a1", "gone"), history.played.map { it.state.details.episodeKey }.toSet())
        assertEquals("First Light", history.played.single { it.episode != null }.episode!!.title)
        assertEquals(gone, history.played.single { it.episode == null }.state.details)
        assertEquals(listOf("gone2"), history.missing.map { it.state.details.episodeKey })
        val favorites = favorites().first()
        assertEquals("Old Show", favorites.shows.single().let { assertNull(it.show); it.favorite.name })
        assertEquals(gone, favorites.episodes.single().let { assertNull(it.episode); it.favorite.details })
    }

    @Test fun seriesProgressCountsOnlyPlayableEpisodes() = library {
        suspend fun heard() = shows(false).first().single { it.show.key == "a" }.heardCount
        setHeard(details("a1"), true)
        assertEquals(1, heard())
        setHeard(details("a2"), true) // has no audio
        assertEquals(1, heard())
        val page = show("a").first()!!
        assertEquals(1, page.heardCount)
        assertEquals("a4", page.next!!.episode.key)
        for (key in listOf("a4", "a5", "a6")) setHeard(details(key), true)
        assertNull(show("a").first()!!.next)
    }

    @Test fun exportAndRestoreRoundTrip() = library {
        saveProgress(details("a1"), Progress.At(1_000))
        saveProgress(gone, Progress.Heard)
        setRecording(details("a4"), Recording("set-a", "four #2-140s.wav", null, 1))
        setFavorite(catalog { show("a")!! }, true)
        setFavorite(gone, true)
        val text = export()
        val before = app.userDatabase.dao().snapshot()
        restore(UserData(emptyList(), emptyList(), emptyList()))
        assertTrue(history().first().played.isEmpty())
        assertTrue(runCatching { restore(Backup.read(text.dropLast(9))) }.isFailure)
        restore(Backup.read(text))
        assertEquals(before, app.userDatabase.dao().snapshot())
        assertTrue(runCatching { restore(Backup.read("{\"format\":\"x\"}")) }.isFailure)
        // A failure inside the transaction, here a repeated key, must leave the data alone too.
        assertTrue(runCatching { restore(before.copy(favoriteShows = before.favoriteShows + before.favoriteShows)) }.isFailure)
        assertEquals(before, app.userDatabase.dao().snapshot())
    }

    @Test fun settingsSurviveARestart() = runBlocking {
        val file = File(instrumentation.targetContext.filesDir, "datastore/restart.preferences_pb").apply { delete() }
        val first = Job()
        SettingsStore(file, CoroutineScope(Dispatchers.IO + first)).run {
            assertEquals(Settings(), settings.first())
            setSpeed(1.25f); setContinuousPlay(false); setDownloadOnMetered(true); setShowAllShows(true)
        }
        first.cancelAndJoin()
        val second = Job()
        assertEquals(Settings(1.25f, false, true, true), SettingsStore(file, CoroutineScope(Dispatchers.IO + second)).settings.first())
        second.cancelAndJoin()
    }
}
