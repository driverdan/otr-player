package app.otrplayer.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class BackupException(message: String) : Exception(message)

/** Reads and writes the file used to export and restore the user's data. */
object Backup {
    private const val FORMAT = "otr-player-backup"
    private const val VERSION = 1

    fun write(data: UserData, exportedAt: Long): String = JSONObject()
        .put("format", FORMAT)
        .put("version", VERSION)
        .put("exportedAt", exportedAt)
        .put("episodes", JSONArray(data.states.map { state ->
            details(state.details)
                .put("heard", state.heard)
                .put("positionMs", state.positionMs)
                .putOpt("lastPlayedAt", state.lastPlayedAt)
                .putOpt("recordingItem", state.recordingItem)
                .putOpt("recordingFile", state.recordingFile)
        }))
        .put("favoriteShows", JSONArray(data.favoriteShows.map {
            JSONObject().put("showKey", it.showKey).put("showName", it.name).put("addedAt", it.addedAt)
        }))
        .put("favoriteEpisodes", JSONArray(data.favoriteEpisodes.map { details(it.details).put("addedAt", it.addedAt) }))
        .toString(1)

    /** Checks the whole file before returning anything. */
    fun read(text: String): UserData {
        try {
            val root = JSONObject(text)
            if (root.optString("format") != FORMAT) throw BackupException("This is not an OTR Player backup.")
            if (root.getInt("version") > VERSION) throw BackupException("This backup was made by a newer version of the app.")
            val data = UserData(
                states = root.getJSONArray("episodes").objects().map {
                    EpisodeState(
                        details = details(it),
                        heard = it.getBoolean("heard"),
                        positionMs = it.getLong("positionMs").also { ms -> if (ms < 0) throw JSONException("negative position") },
                        lastPlayedAt = if (it.has("lastPlayedAt")) it.getLong("lastPlayedAt") else null,
                        recordingItem = it.text("recordingItem"),
                        recordingFile = it.text("recordingFile"),
                    )
                },
                favoriteShows = root.getJSONArray("favoriteShows").objects().map {
                    FavoriteShow(it.getString("showKey"), it.getString("showName"), it.getLong("addedAt"))
                },
                favoriteEpisodes = root.getJSONArray("favoriteEpisodes").objects().map {
                    FavoriteEpisode(details(it), it.getLong("addedAt"))
                },
            )
            fun unique(keys: List<String>) = keys.size == keys.toSet().size
            if (!unique(data.states.map { it.details.episodeKey }) || !unique(data.favoriteShows.map { it.showKey }) ||
                !unique(data.favoriteEpisodes.map { it.details.episodeKey })
            ) throw JSONException("repeated entry")
            return data
        } catch (e: JSONException) {
            throw BackupException("The file is damaged or is not an OTR Player backup.")
        }
    }

    private fun details(d: EpisodeDetails) = JSONObject()
        .put("episodeKey", d.episodeKey)
        .put("showKey", d.showKey)
        .put("showName", d.showName)
        .putOpt("title", d.title)
        .put("date", d.dateText)
        .putOpt("number", d.number)

    private fun details(o: JSONObject) = EpisodeDetails(
        episodeKey = o.getString("episodeKey"),
        showKey = o.getString("showKey"),
        showName = o.getString("showName"),
        title = o.text("title"),
        dateText = o.getString("date"),
        number = if (o.has("number")) o.getInt("number") else null,
    )

    private fun JSONObject.text(name: String) = if (has(name)) getString(name) else null
    private fun JSONArray.objects() = (0 until length()).map(::getJSONObject)
}
