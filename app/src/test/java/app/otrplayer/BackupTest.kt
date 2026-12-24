package app.otrplayer

import app.otrplayer.data.Backup
import app.otrplayer.data.BackupException
import app.otrplayer.data.EpisodeDetails
import app.otrplayer.data.EpisodeState
import app.otrplayer.data.FavoriteEpisode
import app.otrplayer.data.FavoriteShow
import app.otrplayer.data.UserData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupTest {
    private val full = EpisodeDetails("k1", "s1", "Duffy's \"Tavern\"", "Café — #1", "1950-01-02", 7)
    private val bare = EpisodeDetails("k2", "s1", "Show", null, "xxxx-xx-xx", null)
    private val data = UserData(
        listOf(EpisodeState(full, true, 0, 1234, "item", "a/b.mp3"), EpisodeState(bare, false, 600_000, null, null, null)),
        listOf(FavoriteShow("s1", "Show", 5)),
        listOf(FavoriteEpisode(bare, 6)),
    )
    private val text = Backup.write(data, 99)

    @Test fun `a backup reads back the same`() = assertEquals(data, Backup.read(text))

    @Test fun `an empty backup is valid`() {
        val empty = UserData(emptyList(), emptyList(), emptyList())
        assertEquals(empty, Backup.read(Backup.write(empty, 0)))
    }

    @Test fun `damaged and foreign files are refused`() {
        val bad = listOf(
            "", "not json", "{}", "[1,2]", text.dropLast(20), text.replace("otr-player-backup", "other"),
            text.replace("\"version\": 1", "\"version\": 2"), text.replace("\"heard\": true", "\"heard\": \"maybe\""),
            text.replace("\"episodeKey\": \"k1\"", "\"episodeKey\": \"k2\""), text.replace("600000", "-1"),
            text.replace("\"favoriteShows\"", "\"other\""),
        )
        for (b in bad) assertThrows(b.take(60), BackupException::class.java) { Backup.read(b) }
    }
}
