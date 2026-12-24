package app.otrplayer.data

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.Closeable
import java.io.File
import java.text.Normalizer

data class Show(
    val id: Long,
    val key: String,
    val name: String,
    val episodeCount: Int,
    val playableCount: Int,
)

enum class Availability { PLAYABLE, SURVIVES, NOT_KNOWN_TO_SURVIVE }

data class Episode(
    val id: Long,
    val key: String,
    val showId: Long,
    val showKey: String,
    val showName: String,
    val position: Int,
    val number: Int?,
    val title: String?,
    val dateText: String,
    val availability: Availability,
) {
    val playable get() = availability == Availability.PLAYABLE
    val details get() = EpisodeDetails(key, showKey, showName, title, dateText, number)
}

data class Recording(
    val item: String,
    val file: String,
    val durationMs: Long?,
    val size: Long,
) {
    /** Identifies the recording's download, and stays the same when the catalog is rebuilt. */
    val id get() = "$item/$file"
}

data class SearchResults(val shows: List<Show>, val episodes: List<Episode>, val moreEpisodes: Boolean)

/** The bundled catalog. Every call reads the database, so call it off the main thread. */
class Catalog(file: File) : Closeable {
    private val db = SQLiteDatabase.openDatabase(
        file.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
    )

    fun shows(includeWithoutAudio: Boolean): List<Show> =
        query("$SHOW ${if (includeWithoutAudio) "" else "WHERE playable_count > 0"} ORDER BY sort_name, name", map = ::show)

    fun show(key: String): Show? = query("$SHOW WHERE key = ?", key, map = ::show).firstOrNull()

    fun episodes(showKey: String): List<Episode> =
        query("$EPISODE WHERE s.key = ? ORDER BY e.position", showKey, map = ::episode)

    fun episode(key: String): Episode? = query("$EPISODE WHERE e.key = ?", key, map = ::episode).firstOrNull()

    /** The recordings of an episode, with the default first. */
    fun recordings(episodeKey: String): List<Recording> = query(
        "SELECT item, file, duration_ms, size FROM recordings " +
            "WHERE episode_id = (SELECT id FROM episodes WHERE key = ?) ORDER BY rank",
        episodeKey, map = ::recording,
    )

    /** All recordings of a show's playable episodes, by episode key, with each default first. */
    fun showRecordings(showKey: String): Map<String, List<Recording>> = query(
        "SELECT r.item, r.file, r.duration_ms, r.size, e.key FROM recordings r JOIN episodes e ON e.id = r.episode_id " +
            "WHERE e.show_id = (SELECT id FROM shows WHERE key = ?) ORDER BY e.position, r.rank",
        showKey,
    ) { it.getString(4) to recording(it) }.groupBy({ it.first }, { it.second })

    fun nextPlayable(episode: Episode): Episode? = query(
        "$EPISODE WHERE e.playable AND e.show_id = ? AND e.position > ? ORDER BY e.position LIMIT 1",
        episode.showId, episode.position, map = ::episode,
    ).firstOrNull()

    fun previousPlayable(episode: Episode): Episode? = query(
        "$EPISODE WHERE e.playable AND e.show_id = ? AND e.position < ? ORDER BY e.position DESC LIMIT 1",
        episode.showId, episode.position, map = ::episode,
    ).firstOrNull()

    fun search(text: String, playableOnly: Boolean, limit: Int = 200): SearchResults {
        val words = searchText(text).split(' ').filter(String::isNotEmpty)
        if (words.isEmpty()) return SearchResults(emptyList(), emptyList(), false)
        val match = words.joinToString(" ") { "$it*" }
        val shows = query(
            "$SHOW WHERE id IN (SELECT docid FROM show_search WHERE show_search MATCH ?) " +
                "${if (playableOnly) "AND playable_count > 0" else ""} ORDER BY playable_count = 0, sort_name",
            match, map = ::show,
        )
        val episodes = query(
            "$EPISODE WHERE e.id IN (SELECT docid FROM episode_search WHERE episode_search MATCH ?) " +
                "${if (playableOnly) "AND e.playable" else ""} " +
                "ORDER BY NOT e.playable, s.sort_name, e.position LIMIT ${limit + 1}",
            match, map = ::episode,
        )
        return SearchResults(shows, episodes.take(limit), episodes.size > limit)
    }

    /** For each show, how many of [episodeKeys] are playable episodes of it. */
    fun countPlayable(episodeKeys: Collection<String>): Map<String, Int> {
        val counts = HashMap<String, Int>()
        for (keys in episodeKeys.chunked(MAX_VARIABLES)) {
            query(
                "SELECT s.key, count(*) FROM episodes e JOIN shows s ON s.id = e.show_id " +
                    "WHERE e.playable AND e.key IN (${marks(keys)}) GROUP BY s.key",
                *keys.toTypedArray(),
            ) { it.getString(0) to it.getInt(1) }.forEach { (show, n) -> counts.merge(show, n, Int::plus) }
        }
        return counts
    }

    fun episodesByKey(keys: Collection<String>): Map<String, Episode> = keys.chunked(MAX_VARIABLES)
        .flatMap { query("$EPISODE WHERE e.key IN (${marks(it)})", *it.toTypedArray(), map = ::episode) }
        .associateBy(Episode::key)

    fun showsByKey(keys: Collection<String>): Map<String, Show> = keys.chunked(MAX_VARIABLES)
        .flatMap { query("$SHOW WHERE key IN (${marks(it)})", *it.toTypedArray(), map = ::show) }
        .associateBy(Show::key)

    override fun close() = db.close()

    private fun marks(keys: List<String>) = keys.joinToString(",") { "?" }

    private fun <T> query(sql: String, vararg args: Any, map: (Cursor) -> T): List<T> =
        // rawQuery binds everything as text, so numbers go in through a typed cursor factory.
        db.rawQueryWithFactory({ _, driver, table, query ->
            args.forEachIndexed { i, arg ->
                when (arg) {
                    is Number -> query.bindLong(i + 1, arg.toLong())
                    else -> query.bindString(i + 1, arg.toString())
                }
            }
            android.database.sqlite.SQLiteCursor(driver, table, query)
        }, sql, null, "").use { cursor ->
            buildList(cursor.count) { while (cursor.moveToNext()) add(map(cursor)) }
        }

    private fun show(c: Cursor) = Show(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3), c.getInt(4))

    private fun episode(c: Cursor) = Episode(
        id = c.getLong(0),
        key = c.getString(1),
        showId = c.getLong(2),
        showKey = c.getString(3),
        showName = c.getString(4),
        position = c.getInt(5),
        number = if (c.isNull(6)) null else c.getInt(6),
        title = c.getString(7)?.takeIf(String::isNotBlank),
        dateText = c.getString(8),
        availability = when {
            c.getInt(10) != 0 -> Availability.PLAYABLE
            c.getInt(9) != 0 -> Availability.SURVIVES
            else -> Availability.NOT_KNOWN_TO_SURVIVE
        },
    )

    private fun recording(c: Cursor) =
        Recording(c.getString(0), c.getString(1), if (c.isNull(2)) null else c.getLong(2), c.getLong(3))

    private companion object {
        const val MAX_VARIABLES = 900 // SQLite allowed only 999 before Android 12
        const val SHOW = "SELECT id, key, name, episode_count, playable_count FROM shows"
        const val EPISODE = "SELECT e.id, e.key, e.show_id, s.key, s.name, e.position, e.episode_number, e.title, " +
            "e.date_text, e.known_to_exist, e.playable FROM episodes e JOIN shows s ON s.id = e.show_id"
    }
}

/** Prepares text the way `search_text` in tools/catalog/output.py prepared the index. */
fun searchText(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFKD)
    .replace(Regex("\\p{Mn}+"), "")
    .lowercase()
    .replace(Regex("['’‘`]"), "")
    .replace(Regex("[^a-z0-9]+"), " ")
    .trim()
