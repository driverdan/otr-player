package app.otrplayer

import app.otrplayer.data.Availability
import app.otrplayer.data.Episode
import app.otrplayer.data.EpisodeItem
import app.otrplayer.data.EpisodeState
import app.otrplayer.data.Recording
import app.otrplayer.data.Show
import app.otrplayer.data.ShowPage
import app.otrplayer.downloads.DownloadItem
import app.otrplayer.downloads.DownloadStatus
import app.otrplayer.ui.notYetDownloaded
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadSelectionTest {
    private fun item(n: Int, playable: Boolean = true, choice: Recording? = null): EpisodeItem {
        val episode = Episode(n.toLong(), "e$n", 1, "s", "Show", n, n, "T$n", "1950-01-01",
            if (playable) Availability.PLAYABLE else Availability.SURVIVES)
        return EpisodeItem(episode, choice?.let { EpisodeState(episode.details, recordingItem = it.item, recordingFile = it.file) })
    }
    private fun recording(name: String) = Recording("item", name, null, 100)

    private fun download(n: Int, file: String, status: DownloadStatus) = DownloadItem(item(n).episode.details, recording(file), status)

    @Test fun `downloaded, pending and unplayable episodes are left out, failed ones are not`() {
        val second = recording("2b")
        val page = ShowPage(Show(1, "s", "Show", 5, 4), listOf(item(1), item(2, choice = second), item(3, playable = false), item(4), item(5)))
        val recordings = mapOf(
            "e1" to listOf(recording("1a")), "e2" to listOf(recording("2a"), second),
            "e4" to listOf(recording("4a"), recording("4b")), "e5" to listOf(recording("5a")),
        )
        val chosen = notYetDownloaded(page, recordings, listOf(
            download(1, "1a", DownloadStatus.COMPLETED), download(4, "4b", DownloadStatus.QUEUED), download(5, "5a", DownloadStatus.FAILED),
        ))
        assertEquals(listOf("e2" to "2b", "e5" to "5a"), chosen.map { it.first.episodeKey to it.second.file })
    }
}
