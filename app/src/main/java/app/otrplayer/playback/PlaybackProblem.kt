package app.otrplayer.playback

import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy

enum class PlaybackProblem(val message: String) {
    CONNECTION("Can't reach archive.org. Check your connection and try again."),
    GONE("This recording is no longer available on archive.org."),
    SERVER("archive.org is having trouble. Try again in a little while."),
    OTHER("This recording could not be played."),
}

fun playbackProblem(error: PlaybackException): PlaybackProblem {
    val status = generateSequence<Throwable>(error) { it.cause }
        .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode
    return when {
        status != null && isGone(status) -> PlaybackProblem.GONE
        status != null -> PlaybackProblem.SERVER
        error.errorCode in 2000..2999 -> PlaybackProblem.CONNECTION
        else -> PlaybackProblem.OTHER
    }
}

/** archive.org answers 403 for files that were withdrawn. */
fun isGone(status: Int) = status == 403 || status == 404 || status == 410

/** Reports a missing file at once, instead of asking for it several more times. */
class ArchiveErrorPolicy : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val error = info.exception
        if (error is HttpDataSource.InvalidResponseCodeException && isGone(error.responseCode)) return C.TIME_UNSET
        return super.getRetryDelayMsFor(info)
    }
}
