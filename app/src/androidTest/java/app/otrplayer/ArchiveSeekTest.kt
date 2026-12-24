package app.otrplayer

import android.os.Bundle
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.test.platform.app.InstrumentationRegistry
import app.otrplayer.playback.archiveExtractors
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Checks seeking in real files from archive.org. Run it by hand with `-e urls <url>,<url>...`.
 * Where the player cannot know the length in advance, add the true one as `<url>@<milliseconds>`.
 *
 * It seeks to 12 seconds before the end and measures how long the rest really lasts. An inexact
 * seek shows up as a difference.
 */
class ArchiveSeekTest {
    @Test fun seekingIsAccurate() {
        val urls = InstrumentationRegistry.getArguments().getString("urls").orEmpty().split(',').filter(String::isNotBlank)
        assumeTrue(urls.isNotEmpty())
        val players = onMain {
            urls.map { url ->
                ExoPlayer.Builder(instrumentation.targetContext)
                    .setMediaSourceFactory(DefaultMediaSourceFactory(instrumentation.targetContext, archiveExtractors)).build().apply { setMediaItem(MediaItem.fromUri(url.substringBefore('@'))); prepare() }
            }
        }
        val results = players.mapIndexed { i, player ->
            waitFor("${urls[i]} to load", 60) { onMain { player.playbackState == Player.STATE_READY } }
            onMain { (urls[i].substringAfter('@', "").toLongOrNull() ?: player.duration) to player.isCurrentMediaItemSeekable }
        }
        players.forEachIndexed { i, player ->
            onMain { player.volume = 0f; player.seekTo(results[i].first - 12_000) }
            waitFor("the seek", 60) { onMain { player.playbackState == Player.STATE_READY } }
            val from = SystemClock.elapsedRealtime()
            onMain { player.play() }
            waitFor("the end", 60) { onMain { player.playbackState == Player.STATE_ENDED } }
            val report = "duration=${results[i].first} seekable=${results[i].second} last12s=${SystemClock.elapsedRealtime() - from}ms ${urls[i].substringAfterLast('/')}"
            instrumentation.sendStatus(0, Bundle().apply { putString("stream", "\n$report") })
            onMain { player.release() }
        }
    }
}
