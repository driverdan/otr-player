package app.otrplayer

import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.test.platform.app.InstrumentationRegistry
import app.otrplayer.playback.archiveExtractors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class ArchiveSeekTest {
    /** A minute of silent MP3 whose bitrate changes, with nothing in the file to say so. */
    @Test fun aVariableFileWithoutAnIndexSeeksAccurately() {
        val file = File(instrumentation.targetContext.cacheDir, "variable.mp3")
        val frames = 60 * 44_100 / 1152
        file.outputStream().buffered().use { out ->
            repeat(frames) {
                val (index, kbps) = if (it % 4 == 0) 1 to 32 else 9 to 128
                out.write(ByteArray(144 * kbps * 1000 / 44_100).also { frame ->
                    frame[0] = 0xFF.toByte(); frame[1] = 0xFB.toByte(); frame[2] = (index shl 4).toByte()
                })
            }
        }
        val length = frames * 1152 * 1000L / 44_100
        val player = onMain {
            ExoPlayer.Builder(instrumentation.targetContext)
                .setMediaSourceFactory(DefaultMediaSourceFactory(instrumentation.targetContext, archiveExtractors)).build().apply {
                    setMediaItem(MediaItem.fromUri(Uri.fromFile(file))); volume = 0f; seekTo(length - 3_000); prepare()
                }
        }
        try {
            waitFor("the seek") { onMain { player.playbackState == Player.STATE_READY } }
            val from = SystemClock.elapsedRealtime()
            onMain { player.play() }
            waitFor("the end") { onMain { player.playbackState == Player.STATE_ENDED } }
            val rest = SystemClock.elapsedRealtime() - from
            assertTrue("the last 3 seconds took $rest ms", rest in 2_500..4_500)
            assertEquals(length.toDouble(), onMain { player.duration }.toDouble(), 200.0)
        } finally {
            onMain { player.release() }
            file.delete()
        }
    }

    /**
     * Checks seeking in real files from archive.org. Run it by hand with `-e urls <url>,<url>...`.
     * Where the player cannot know the length in advance, add the true one as `<url>@<milliseconds>`.
     *
     * It seeks to 12 seconds before the end and measures how long the rest really lasts. An inexact
     * seek shows up as a difference.
     */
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
