package app.otrplayer.playback

import app.otrplayer.data.EpisodeDetails
import app.otrplayer.data.Library
import app.otrplayer.data.Progress
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

private const val HEARD_REMAINING_MS = 30_000L
private const val SHORT_RECORDING_MS = 120_000L

/** Whether stopping at [positionMs] counts as having heard the episode. */
fun countsAsHeard(positionMs: Long, durationMs: Long?): Boolean = when {
    durationMs == null -> false
    durationMs < SHORT_RECORDING_MS -> positionMs >= durationMs
    else -> positionMs >= durationMs - HEARD_REMAINING_MS
}

/** Decides what to record about the current episode as the player reports events. */
class ProgressTracker(private val save: (EpisodeDetails, Progress) -> Unit) {
    private var current: EpisodeDetails? = null
    private var played = false
    private var ended = false

    /** Another episode became current. Nothing is recorded until it plays. */
    fun start(episode: EpisodeDetails) {
        current = episode
        played = false
        ended = false
    }

    fun playing() {
        played = true
        ended = false
    }

    /** The user moved within the episode, so it is no longer at its end. */
    fun sought() {
        ended = false
    }

    fun at(positionMs: Long, durationMs: Long?) {
        val episode = current ?: return
        if (!played || ended) return
        save(episode, if (countsAsHeard(positionMs, durationMs)) Progress.Heard else Progress.At(positionMs))
    }

    fun ended() {
        val episode = current ?: return
        if (!played || ended) return
        ended = true
        save(episode, Progress.Heard)
    }
}

/** Saves progress in order, and keeps going after the playback service stops. */
class ProgressWriter(library: Library, scope: CoroutineScope) {
    private sealed interface Entry
    private class Save(val episode: EpisodeDetails, val progress: Progress) : Entry
    private class Flush(val done: CompletableDeferred<Unit>) : Entry

    private val queue = Channel<Entry>(Channel.UNLIMITED)

    init {
        scope.launch {
            for (entry in queue) when (entry) {
                is Save -> library.saveProgress(entry.episode, entry.progress)
                is Flush -> entry.done.complete(Unit)
            }
        }
    }

    /**
     * Set while a backup replaces the user's data, so that the player, as it stops, cannot write the
     * old position over it. The next request to play turns saving on again.
     */
    @Volatile var ignoring = false

    fun save(episode: EpisodeDetails, progress: Progress) {
        if (!ignoring) queue.trySend(Save(episode, progress))
    }

    /** Waits until everything saved so far is in the database. */
    suspend fun flush() {
        val done = CompletableDeferred<Unit>()
        queue.send(Flush(done))
        done.await()
    }
}
