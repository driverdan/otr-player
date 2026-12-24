package app.otrplayer.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NowPlaying(
    val episodeKey: String,
    val showKey: String,
    val showName: String,
    val title: String,
    val date: String,
    val recordingId: String,
    /** The user wants it to play, even if it is still loading. */
    val playing: Boolean,
    val loading: Boolean,
    val durationMs: Long,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
)

/** The screens' link to [PlaybackService]. Use it on the main thread. */
class PlayerConnection(private val context: Context) {
    private var future: ListenableFuture<MediaController>? = null
    private val controller get() = future?.takeIf { it.isDone && !it.isCancelled }?.let { runCatching { it.get() }.getOrNull() }
    private var pending: PlayRequest? = null

    private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    val nowPlaying = _nowPlaying.asStateFlow()

    val connected get() = controller != null
    val positionMs get() = controller?.currentPosition ?: 0

    fun connect() = connect(again = false)

    private fun connect(again: Boolean) {
        if (future != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val listener = object : MediaController.Listener {
            override fun onDisconnected(controller: MediaController) {
                if (this@PlayerConnection.controller !== controller) return
                disconnect() // so that the next use connects again
                _nowPlaying.value = null
            }
        }
        future = MediaController.Builder(context, token).setListener(listener).buildAsync().also { connecting ->
            connecting.addListener({
                if (connecting !== future) return@addListener
                if (controller == null) {
                    // The service may have been shutting down. Try once more if the user is waiting.
                    disconnect()
                    if (pending != null && !again) connect(again = true) else pending = null
                    return@addListener
                }
                controller?.addListener(object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) = publish(player)
                })
                controller?.let(::publish)
                pending?.let(::play)
                pending = null
            }, ContextCompat.getMainExecutor(context))
        }
    }

    fun disconnect() {
        val old = future ?: return
        future = null
        MediaController.releaseFuture(old)
    }

    /** Plays an episode, resuming where the user stopped unless told otherwise. */
    fun play(request: PlayRequest) {
        val player = controller ?: run { pending = request; return connect() }
        player.setMediaItem(request.toMediaItem())
        player.prepare()
        player.play()
    }

    fun togglePlaying() {
        val player = controller ?: return
        if (player.playWhenReady && player.playbackState != Player.STATE_ENDED && player.playbackState != Player.STATE_IDLE) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        }
    }

    fun retry() {
        controller?.run { prepare(); play() }
    }

    /** Stops and unloads the current episode, keeping its position. */
    fun stop() {
        controller?.run { stop(); clearMediaItems() }
    }

    fun pause() { controller?.pause() }
    fun seekTo(positionMs: Long) { controller?.seekTo(positionMs) }
    fun skipBack() { controller?.seekBack() }
    fun skipForward() { controller?.seekForward() }
    fun next() { controller?.seekToNextMediaItem() }
    fun previous() { controller?.seekToPreviousMediaItem() }

    /** After an episode's position is cleared by hand, a paused player must not go on from the old one. */
    fun forgetPosition(episodeKey: String) {
        controller?.takeIf { it.currentMediaItem?.mediaId == episodeKey && !it.playWhenReady }?.seekTo(0)
    }

    private fun publish(player: Player) {
        val item = player.currentMediaItem
        if (item == null) {
            _nowPlaying.value = null
            return
        }
        // Until the service has worked out what to play, there is only a key. Keep showing the last one.
        val extras = item.mediaMetadata.extras ?: return
        _nowPlaying.value = NowPlaying(
            episodeKey = item.mediaId,
            showKey = extras.getString("showKey").orEmpty(),
            showName = item.mediaMetadata.artist?.toString().orEmpty(),
            title = item.mediaMetadata.title?.toString().orEmpty(),
            date = item.mediaMetadata.subtitle?.toString().orEmpty(),
            recordingId = extras.getString("recording").orEmpty(),
            playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED && player.playbackState != Player.STATE_IDLE,
            loading = player.playbackState == Player.STATE_BUFFERING,
            durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: extras.getLong("durationMs"),
            hasPrevious = player.hasPreviousMediaItem(),
            hasNext = player.hasNextMediaItem(),
        )
    }
}
