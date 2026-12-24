package app.otrplayer.playback

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import app.otrplayer.data.Episode
import app.otrplayer.data.EpisodeDetails
import app.otrplayer.data.Library
import app.otrplayer.data.Recording
import app.otrplayer.downloads.Downloads
import app.otrplayer.ui.displayDate
import app.otrplayer.ui.displayTitle

/** An episode and the recording of it to play. [episode] is null if the catalog no longer has it. */
data class Track(val details: EpisodeDetails, val episode: Episode?, val recording: Recording)

/** What the app asks the playback service for. The service fills in the rest. */
data class PlayRequest(val episodeKey: String, val downloadId: String? = null, val fromStart: Boolean = false) {
    fun toMediaItem(): MediaItem = MediaItem.Builder().setMediaId(episodeKey).setRequestMetadata(
        MediaItem.RequestMetadata.Builder().setExtras(Bundle().apply {
            putString("download", downloadId)
            putBoolean("fromStart", fromStart)
        }).build()
    ).build()

    companion object {
        fun from(item: MediaItem): PlayRequest {
            val extras = item.requestMetadata.extras
            return PlayRequest(item.mediaId, extras?.getString("download"), extras?.getBoolean("fromStart") ?: false)
        }
    }
}

/** Works out which recording of an episode to play and which episodes surround it. */
class TrackResolver(
    private val library: Library,
    private val downloads: Downloads,
    private val progress: ProgressWriter,
    private val audioBaseUrl: String,
) {
    suspend fun track(episodeKey: String, downloadId: String? = null): Track? {
        val (episode, recordings) = library.catalog { episode(episodeKey) to recordings(episodeKey) }
        val downloaded = downloads.completed()
        // A download can outlive its catalog entry. It then plays from its own saved details.
        if (episode == null || recordings.isEmpty() || (downloadId != null && recordings.none { it.id == downloadId })) {
            val download = downloaded.firstOrNull { if (downloadId != null) it.id == downloadId else it.details.episodeKey == episodeKey }
                ?: return null
            return Track(episode?.details ?: download.details, episode, download.recording)
        }
        val state = library.currentState(episodeKey)
        val downloadedIds = downloaded.mapTo(HashSet()) { it.id }
        val recording = recordings.firstOrNull { it.id == downloadId }
            ?: recordings.firstOrNull { it.item == state?.recordingItem && it.file == state.recordingFile }
            ?: recordings.firstOrNull { it.id in downloadedIds }
            ?: recordings.first()
        return Track(episode.details, episode, recording)
    }

    suspend fun neighbours(track: Track): Pair<Track?, Track?> {
        val episode = track.episode ?: return null to null
        val (previous, next) = library.catalog { previousPlayable(episode) to nextPlayable(episode) }
        return previous?.let { track(it.key) } to next?.let { track(it.key) }
    }

    /** Where to start the episode, once any progress still being written is saved. */
    suspend fun resumePosition(episodeKey: String): Long {
        progress.flush()
        return library.currentState(episodeKey)?.positionMs ?: 0
    }

    fun mediaItem(track: Track): MediaItem = MediaItem.Builder()
        .setMediaId(track.details.episodeKey)
        .setUri(archiveUrl(audioBaseUrl, track.recording))
        .setTag(track)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(displayTitle(track.details.title))
                .setArtist(track.details.showName)
                .setSubtitle(displayDate(track.details.dateText))
                .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setExtras(Bundle().apply {
                    putString("showKey", track.details.showKey)
                    putString("recording", track.recording.id)
                    putLong("durationMs", track.recording.durationMs ?: 0)
                })
                .build()
        )
        .build()
}

val MediaItem.track get() = localConfiguration?.tag as? Track
