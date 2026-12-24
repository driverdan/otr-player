package app.otrplayer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.otrplayer.data.EpisodeDetails
import app.otrplayer.data.Settings
import app.otrplayer.playback.NowPlaying
import app.otrplayer.playback.SleepTimer
import kotlinx.coroutines.delay

private val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
private val SLEEP_MINUTES = listOf(15, 30, 45, 60, 90)

/** The current position, updated twice a second while visible. */
@Composable
private fun position(playing: NowPlaying): Long {
    val player = LocalActions.current.app.player
    var position by remember(playing.episodeKey) { mutableLongStateOf(player.positionMs) }
    LaunchedEffect(playing) {
        while (true) {
            position = player.positionMs
            delay(500)
        }
    }
    return position
}

@Composable
fun MiniPlayer(playing: NowPlaying) {
    val actions = LocalActions.current
    val problem by actions.app.playbackProblem.collectAsStateWithLifecycle()
    val position = position(playing)
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.testTag("mini player").clickable(onClickLabel = "Open the player") { actions.open(Routes.PLAYER) },
    ) {
        Column {
            // Keeps its space while the duration is unknown, so the bar does not change height when it arrives.
            Box(Modifier.fillMaxWidth().height(4.dp)) {
                if (playing.durationMs > 0) LinearProgressIndicator(
                    { (position.toFloat() / playing.durationMs).coerceIn(0f, 1f) }, Modifier.fillMaxSize(), drawStopIndicator = {},
                )
            }
            Row(Modifier.heightIn(min = 72.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(
                        playing.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 24.sp),
                    )
                    Text(
                        problem?.message ?: playing.showName, maxLines = if (problem == null) 1 else 3, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                PlayPauseIcon(playing)
            }
        }
    }
}

@Composable
private fun PlayPauseIcon(playing: NowPlaying) {
    val player = LocalActions.current.app.player
    IconButton(player::togglePlaying, Modifier.size(56.dp)) {
        if (playing.playing) Icon(Icons.Filled.Pause, "Pause", Modifier.size(36.dp))
        else Icon(Icons.Filled.PlayArrow, "Play", Modifier.size(36.dp))
    }
}

@Composable
fun PlayerScreen() {
    val actions = LocalActions.current
    val app = actions.app
    val now by app.player.nowPlaying.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        val playing = now
        if (playing == null) {
            ScreenBar("Player", back = true)
            return@Column Message("Nothing is playing.")
        }
        val favorite by remember(playing.episodeKey) { app.library.isFavoriteEpisode(playing.episodeKey) }.collectAsStateWithLifecycle(false)
        ScreenBar(playing.showName, back = true) {
            SleepButton()
            FavoriteButton(favorite) { on -> actions.launch { app.setFavorite(playing, on) } }
        }
        PlayerContent(playing)
    }
}

/** Favorites the current episode, from the catalog or, if it is gone, from its saved record. */
private suspend fun app.otrplayer.AppContainer.setFavorite(playing: NowPlaying, on: Boolean) {
    val details = library.catalog { episode(playing.episodeKey) }?.details
        ?: library.currentState(playing.episodeKey)?.details
        ?: EpisodeDetails(playing.episodeKey, playing.showKey, playing.showName, playing.title, "xxxx-xx-xx", null)
    library.setFavorite(details, on)
}

@Composable
private fun PlayerContent(playing: NowPlaying) {
    val actions = LocalActions.current
    val player = actions.app.player
    val problem by actions.app.playbackProblem.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Text(playing.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(playing.date, color = MaterialTheme.colorScheme.onSurfaceVariant)
        problem?.let {
            Text(it.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            Button(player::retry) { Text("Try again") }
        }
        SeekBar(playing)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(player::previous, enabled = playing.hasPrevious) { Icon(Icons.Filled.SkipPrevious, "Previous episode") }
            IconButton(player::skipBack) { Icon(Icons.Filled.FastRewind, "Back 15 seconds") }
            FilledIconButton(player::togglePlaying, Modifier.size(72.dp)) {
                if (playing.playing) Icon(Icons.Filled.Pause, "Pause", Modifier.size(36.dp))
                else Icon(Icons.Filled.PlayArrow, "Play", Modifier.size(36.dp))
            }
            IconButton(player::skipForward) { Icon(Icons.Filled.FastForward, "Forward 30 seconds") }
            IconButton(player::next, enabled = playing.hasNext) { Icon(Icons.Filled.SkipNext, "Next episode") }
        }
        Text(if (playing.loading && problem == null) "Loading…" else "", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SpeedButton()
            TextButton({ actions.openEpisode(playing.episodeKey) }) { Text("Episode details") }
        }
    }
}

@Composable
private fun SeekBar(playing: NowPlaying) {
    val player = LocalActions.current.app.player
    val position = position(playing)
    var dragged by remember(playing.episodeKey) { mutableFloatStateOf(-1f) }
    val duration = playing.durationMs.coerceAtLeast(1)
    val shown = if (dragged >= 0) (dragged * duration).toLong() else position
    Column(Modifier.fillMaxWidth()) {
        Slider(
            value = (shown.toFloat() / duration).coerceIn(0f, 1f),
            onValueChange = { dragged = it },
            onValueChangeFinished = {
                if (dragged >= 0) player.seekTo((dragged * duration).toLong())
                dragged = -1f
            },
            enabled = playing.durationMs > 0,
            modifier = Modifier.semantics { contentDescription = "Position" },
        )
        Row {
            Text(displayDuration(shown), Modifier.testTag("position"))
            Spacer(Modifier.weight(1f))
            Text(if (playing.durationMs > 0) displayDuration(playing.durationMs) else "")
        }
    }
}

@Composable
private fun SpeedButton() {
    val actions = LocalActions.current
    val store = actions.app.settings
    val settings by store.settings.collectAsStateWithLifecycle(Settings())
    var open by remember { mutableStateOf(false) }
    fun label(speed: Float) = "${speed.toString().removeSuffix(".0")}x"
    TextButton({ open = true }) {
        Text("Speed ${label(settings.speed)}")
        DropdownMenu(open, { open = false }) {
            SPEEDS.forEach { speed ->
                DropdownMenuItem({ Text(label(speed)) }, { open = false; actions.launch { store.setSpeed(speed) } })
            }
        }
    }
}

@Composable
private fun SleepButton() {
    val timer = LocalActions.current.app.sleepTimer
    val state by timer.state.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var remaining by remember { mutableLongStateOf(0L) }
    LaunchedEffect(state) {
        while (true) {
            remaining = (state as? SleepTimer.State.Until)?.remainingMs ?: break
            delay(500)
        }
    }
    TextButton({ open = true }) {
        Icon(Icons.Filled.Bedtime, "Sleep timer")
        when (state) {
            SleepTimer.State.Off -> Unit
            SleepTimer.State.EndOfEpisode -> Text(" End of episode")
            is SleepTimer.State.Until -> Text(" ${displayDuration(remaining)}")
        }
        DropdownMenu(open, { open = false }) {
            if (state != SleepTimer.State.Off) DropdownMenuItem({ Text("Cancel sleep timer") }, { open = false; timer.cancel() })
            DropdownMenuItem({ Text("End of episode") }, { open = false; timer.stopAtEndOfEpisode() })
            SLEEP_MINUTES.forEach {
                DropdownMenuItem({ Text("$it minutes") }, { open = false; timer.startMs(it * 60_000L) })
            }
        }
    }
}
