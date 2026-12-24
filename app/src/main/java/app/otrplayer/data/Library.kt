package app.otrplayer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class ShowProgress(val show: Show, val heardCount: Int)

data class EpisodeItem(val episode: Episode, val state: EpisodeState?) {
    val heard get() = state?.heard == true
}

data class ShowPage(val show: Show, val episodes: List<EpisodeItem>) {
    val heardCount = episodes.count { it.episode.playable && it.heard }

    /** Where continuing the series picks up: the first playable episode not yet heard. */
    val next = episodes.firstOrNull { it.episode.playable && !it.heard }
}

/** A record together with its catalog entry, which is null if the catalog no longer has it. */
data class HistoryItem(val state: EpisodeState, val episode: Episode?)
data class FavoriteShowItem(val favorite: FavoriteShow, val show: Show?)
data class FavoriteEpisodeItem(val favorite: FavoriteEpisode, val episode: Episode?)
data class Favorites(val shows: List<FavoriteShowItem>, val episodes: List<FavoriteEpisodeItem>)
data class History(
    val started: List<HistoryItem>,
    val played: List<HistoryItem>,
    /** Episodes only marked by hand whose catalog entry is gone, so they can be seen nowhere else. */
    val missing: List<HistoryItem>,
)

/** Combines the read-only catalog with the user's own records. */
@OptIn(ExperimentalCoroutinesApi::class)
class Library(private val openCatalog: () -> Catalog, private val dao: UserDao, private val now: () -> Long = System::currentTimeMillis) {
    private val lazyCatalog = lazy(openCatalog)

    /** Runs catalog queries off the main thread. The first call installs the catalog. */
    suspend fun <T> catalog(block: Catalog.() -> T): T = withContext(Dispatchers.IO) { lazyCatalog.value.block() }

    fun shows(includeWithoutAudio: Boolean): Flow<List<ShowProgress>> {
        val shows = flow { emit(catalog { shows(includeWithoutAudio) }) }
        val heard = dao.heardKeys().distinctUntilChanged().map { keys -> catalog { countPlayable(keys) } }
        return combine(shows, heard) { all, counts -> all.map { ShowProgress(it, counts[it.key] ?: 0) } }
            .flowOn(Dispatchers.Default)
    }

    fun show(key: String): Flow<ShowPage?> {
        val catalogPage = flow { emit(catalog { show(key)?.let { it to episodes(key) } }) }
        return combine(catalogPage, dao.showStates(key)) { page, states ->
            page?.let { (show, episodes) ->
                val byKey = states.associateBy { it.details.episodeKey }
                ShowPage(show, episodes.map { EpisodeItem(it, byKey[it.key]) })
            }
        }.conflate().flowOn(Dispatchers.Default)
    }

    fun state(episodeKey: String): Flow<EpisodeState?> = dao.stateFlow(episodeKey)
    suspend fun currentState(episodeKey: String): EpisodeState? = dao.state(episodeKey)

    fun history(): Flow<History> = combine(dao.started(), dao.history(), dao.heardElsewhere()) { started, played, marked ->
        val episodes = catalog { episodesByKey((started + played + marked).map { it.details.episodeKey }.distinct()) }
        fun items(states: List<EpisodeState>) = states.map { HistoryItem(it, episodes[it.details.episodeKey]) }
        History(items(started), items(played), items(marked).filter { it.episode == null })
    }.conflate()

    fun favorites(): Flow<Favorites> = combine(dao.favoriteShows(), dao.favoriteEpisodes()) { shows, episodes ->
        val knownShows = catalog { showsByKey(shows.map(FavoriteShow::showKey)) }
        val knownEpisodes = catalog { episodesByKey(episodes.map { it.details.episodeKey }) }
        Favorites(
            shows.map { FavoriteShowItem(it, knownShows[it.showKey]) },
            episodes.map { FavoriteEpisodeItem(it, knownEpisodes[it.details.episodeKey]) },
        )
    }

    fun isFavoriteShow(key: String) = dao.isFavoriteShow(key)
    fun isFavoriteEpisode(key: String) = dao.isFavoriteEpisode(key)

    suspend fun setFavorite(show: Show, favorite: Boolean) =
        if (favorite) dao.addFavorite(FavoriteShow(show.key, show.name, now())) else dao.removeFavoriteShow(show.key)

    suspend fun setFavorite(episode: EpisodeDetails, favorite: Boolean) =
        if (favorite) dao.addFavorite(FavoriteEpisode(episode, now())) else dao.removeFavoriteEpisode(episode.episodeKey)

    suspend fun removeFavoriteShow(key: String) = dao.removeFavoriteShow(key)

    /** Marks an episode by hand. Unlike playing it, this does not add it to the history. */
    suspend fun setHeard(episode: EpisodeDetails, heard: Boolean) =
        dao.update(episode) { it.copy(heard = heard, positionMs = 0) }

    suspend fun setRecording(episode: EpisodeDetails, recording: Recording) =
        dao.update(episode) { it.copy(recordingItem = recording.item, recordingFile = recording.file, positionMs = 0) }

    suspend fun saveProgress(episode: EpisodeDetails, progress: Progress) = dao.update(episode) {
        when (progress) {
            Progress.Heard -> it.copy(heard = true, positionMs = 0, lastPlayedAt = now())
            is Progress.At -> it.copy(positionMs = progress.positionMs, lastPlayedAt = now())
        }
    }

    suspend fun export(): String = Backup.write(dao.snapshot(), now())

    /** Replaces all of the user's data. [Backup.read] has already checked it. */
    suspend fun restore(backup: UserData) = dao.replaceAll(backup)
}

sealed interface Progress {
    data object Heard : Progress
    data class At(val positionMs: Long) : Progress
}
