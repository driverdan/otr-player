package app.otrplayer.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.otrplayer.MainActivity
import app.otrplayer.container
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Plays episodes, moves through a series and records progress.
 *
 * The playlist holds the previous, current and next playable episodes. Having the next one queued
 * before the current one ends keeps playback going while the screen is off.
 */
class PlaybackService : MediaSessionService() {
    private val scope = MainScope()
    private val tracks get() = container.tracks
    private val tracker by lazy { ProgressTracker(container.progress::save) }
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaSession
    private var saving: Job? = null
    private var resuming: Job? = null
    /** Lengths the player has found, by recording. The catalog's can be missing or slightly off. */
    private val durations = HashMap<String, Long>()

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(container.downloads.playbackSource, archiveExtractors)
                    .setLoadErrorHandlingPolicy(ArchiveErrorPolicy())
            )
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(SKIP_BACK_MS)
            .setSeekForwardIncrementMs(SKIP_FORWARD_MS)
            // "Previous" always means the previous episode; skipping back covers the rest.
            .setMaxSeekToPreviousPositionMs(Long.MAX_VALUE)
            .build()
        player.addListener(Listener())
        val openPlayer = Intent(this, MainActivity::class.java).putExtra(MainActivity.OPEN_PLAYER, true)
        session = MediaSession.Builder(this, player)
            .setCallback(Callback())
            .setSessionActivity(
                PendingIntent.getActivity(this, 0, openPlayer, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            .build()

        val settings = container.settings.settings
        scope.launch { settings.map { it.speed }.distinctUntilChanged().collect { player.setPlaybackSpeed(it) } }
        scope.launch {
            combine(settings, container.sleepTimer.state) { s, sleep ->
                !s.continuousPlay || sleep == SleepTimer.State.EndOfEpisode
            }.collect { player.pauseAtEndOfMediaItems = it }
        }
        scope.launch {
            container.sleepTimer.state.collectLatest {
                if (it is SleepTimer.State.Until) {
                    // delay() does not count time the device sleeps, which it can while paused.
                    while (it.remainingMs > 0) delay(it.remainingMs.coerceAtMost(TIMER_CHECK_MS))
                    player.pause()
                    container.sleepTimer.cancel()
                }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        savePosition()
        container.sleepTimer.cancel()
        container.playbackProblem.value = null
        scope.cancel()
        session.release()
        player.release()
        super.onDestroy()
    }

    private fun savePosition(positionMs: Long = player.currentPosition) {
        // With nothing loaded, or until the saved position is restored, the player's own position means nothing.
        if (player.currentMediaItem != null && resuming?.isActive != true) tracker.at(positionMs, duration(player.currentMediaItem))
    }

    private fun duration(item: MediaItem?): Long? = item?.track?.recording?.let { durations[it.id] ?: it.durationMs }

    /** Remembers the current recording's length, which is still needed just after it is left. */
    private fun noteDuration() {
        val recording = player.currentMediaItem?.track?.recording ?: return
        if (player.duration != C.TIME_UNSET && player.duration > 0) durations[recording.id] = player.duration
    }

    private fun started(item: MediaItem?) {
        val track = item?.track ?: return
        tracker.start(track.details)
        if (player.isPlaying) playing()
    }

    /** Records the current episode while it plays. The first save comes early, so that it is soon listed as started. */
    private fun playing() {
        tracker.playing()
        saving?.cancel()
        saving = scope.launch {
            delay(FIRST_SAVE_MS)
            while (isActive) {
                savePosition()
                delay(SAVE_INTERVAL_MS)
            }
        }
    }

    /** Moves to where the user last stopped this episode. */
    private fun resume(item: MediaItem) {
        resuming?.cancel()
        resuming = scope.launch {
            val position = tracks.resumePosition(item.mediaId)
            if (position > 0 && player.currentMediaItem?.mediaId == item.mediaId) player.seekTo(position)
        }
    }

    /** Puts the right episodes before and after the current one, leaving the current one alone. */
    private fun surround(item: MediaItem) {
        val track = item.track ?: return
        scope.launch {
            val (previous, next) = tracks.neighbours(track)
            if (player.currentMediaItem?.mediaId != item.mediaId) return@launch
            fun matches(index: Int, wanted: Track?) =
                player.getMediaItemAt(index).track?.recording?.id == wanted?.recording?.id

            var current = player.currentMediaItemIndex
            if (previous != null && current == 1 && matches(0, previous)) Unit else {
                player.removeMediaItems(0, current)
                previous?.let { player.addMediaItem(0, tracks.mediaItem(it)) }
                current = if (previous != null) 1 else 0
            }
            if (next != null && player.mediaItemCount == current + 2 && matches(current + 1, next)) Unit else {
                player.removeMediaItems(current + 1, player.mediaItemCount)
                next?.let { player.addMediaItem(tracks.mediaItem(it)) }
            }
        }
    }

    private fun episodeEnded() {
        tracker.ended()
        if (container.sleepTimer.state.value == SleepTimer.State.EndOfEpisode) container.sleepTimer.cancel()
    }

    private inner class Listener : Player.Listener {
        override fun onTimelineChanged(timeline: Timeline, reason: Int) = noteDuration()

        override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
            val before = old.mediaItem
            val after = new.mediaItem
            if (before != null && before.mediaId == after?.mediaId) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    tracker.sought()
                    savePosition(new.positionMs)
                }
                return
            }
            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) tracker.ended()
            else if (resuming?.isActive != true) tracker.at(old.positionMs, duration(before))
            started(after)
        }

        override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
            if (item == null) return
            noteDuration()
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) started(item) else resume(item)
            surround(item)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) return playing()
            saving?.cancel()
            savePosition()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // A timer that ran out while paused must not stop what the user starts now.
            val sleep = container.sleepTimer.state.value
            if (playWhenReady && sleep is SleepTimer.State.Until && sleep.remainingMs == 0L) container.sleepTimer.cancel()
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) episodeEnded()
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_ENDED && player.mediaItemCount > 0) episodeEnded()
            if (state == Player.STATE_BUFFERING || state == Player.STATE_READY) container.playbackProblem.value = null
        }

        override fun onPlayerError(error: PlaybackException) {
            savePosition()
            container.playbackProblem.value = playbackProblem(error)
        }
    }

    private inner class Callback : MediaSession.Callback {
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            val request = PlayRequest.from(mediaItems.first())
            savePosition()
            container.progress.ignoring = false
            val track = tracks.track(request.episodeKey, request.downloadId)
                ?: throw UnsupportedOperationException("No recording of ${request.episodeKey}")
            val position = if (request.fromStart) 0 else tracks.resumePosition(request.episodeKey)
            // The episodes around it are added once it is current.
            MediaSession.MediaItemsWithStartPosition(listOf(tracks.mediaItem(track)), 0, position)
        }
    }

    companion object {
        const val SKIP_BACK_MS = 15_000L
        const val SKIP_FORWARD_MS = 30_000L
        private const val FIRST_SAVE_MS = 1_000L
        private const val SAVE_INTERVAL_MS = 10_000L
        private const val TIMER_CHECK_MS = 5_000L
    }
}
