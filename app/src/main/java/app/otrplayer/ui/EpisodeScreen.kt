package app.otrplayer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.otrplayer.data.Episode
import app.otrplayer.data.Recording
import app.otrplayer.downloads.DownloadItem
import app.otrplayer.downloads.DownloadStatus
import app.otrplayer.playback.PlayRequest

@Composable
fun EpisodeScreen(episodeKey: String) {
    val library = LocalActions.current.app.library
    val loaded by produceState<Result<Pair<Episode, List<Recording>>?>?>(null, episodeKey) {
        value = Result.success(library.catalog { episode(episodeKey)?.let { it to recordings(episodeKey) } })
    }
    Column {
        val result = loaded
        if (result == null) { ScreenBar("", back = true); return@Column Loading() }
        val (episode, recordings) = result.getOrNull()
            ?: return@Column run { ScreenBar("", back = true); Message("This episode is no longer in the catalog.") }
        EpisodeContent(episode, recordings)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EpisodeContent(episode: Episode, recordings: List<Recording>) {
    val actions = LocalActions.current
    val library = actions.app.library
    val state by remember(episode.key) { library.state(episode.key) }.collectAsStateWithLifecycle(null)
    val favorite by remember(episode.key) { library.isFavoriteEpisode(episode.key) }.collectAsStateWithLifecycle(false)
    val downloads by actions.app.downloads.items.collectAsStateWithLifecycle()
    val waiting by actions.app.downloads.waitingForNetwork.collectAsStateWithLifecycle()
    val playing by actions.app.player.nowPlaying.collectAsStateWithLifecycle()
    val heard = state?.heard == true

    ScreenBar(episode.showName, back = true) {
        FavoriteButton(favorite) { actions.launch { library.setFavorite(episode.details, it) } }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            Text(displayTitle(episode.title), style = MaterialTheme.typography.headlineSmall)
            Text(dateAndNumber(episode.dateText, episode.number))
            Text(listOf(displayAvailability(episode.availability), if (heard) "Heard" else "Not heard").joinToString(" · "))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (recordings.isNotEmpty()) {
                    val current = playing?.takeIf { it.episodeKey == episode.key && it.playing }
                    if (current != null) Button({ actions.open(Routes.PLAYER) }) { Text("Now playing") }
                    else Button({ actions.play(PlayRequest(episode.key)) }) {
                        Icon(Icons.Filled.PlayArrow, null)
                        val position = state?.positionMs ?: 0
                        Text(if (position > 0) "Resume at ${displayDuration(position)}" else "Play")
                    }
                }
                OutlinedButton({
                    actions.launch {
                        library.setHeard(episode.details, !heard)
                        actions.app.player.forgetPosition(episode.key)
                    }
                }) { Text(if (heard) "Mark as not heard" else "Mark as heard") }
                TextButton({ actions.openShow(episode.showKey) }) { Text("All episodes") }
            }
        }
        if (recordings.isEmpty()) return@Column
        val chosen = recordings.chosen(state?.recordingItem, state?.recordingFile)
        val mine = recordings.mapNotNull { downloads[it.id] }
        SectionTitle("Download")
        if (mine.isEmpty()) ListItem(
            headlineContent = { Text("Listen without a connection") },
            supportingContent = { Text(displaySize(chosen.size)) },
            trailingContent = { OutlinedButton({ actions.download(listOf(episode.details to chosen)) }) { Text("Download") } },
        )
        mine.forEach { DownloadRow(it, waiting, showEpisode = false) }

        SectionTitle(if (recordings.size == 1) "Recording" else "Recordings")
        recordings.forEachIndexed { index, recording ->
            val choose = {
                actions.launch {
                    library.setRecording(episode.details, recording)
                    actions.play(PlayRequest(episode.key, downloadId = recording.id, fromStart = true))
                }
            }
            ListItem(
                modifier = if (recordings.size > 1) Modifier.clickable(onClick = choose) else Modifier,
                headlineContent = { Text(recording.file) },
                supportingContent = {
                    Column {
                        val notes = listOfNotNull(
                            recording.durationMs?.let(::displayDuration), displaySize(recording.size),
                            "Default".takeIf { index == 0 && recordings.size > 1 },
                        )
                        Text(notes.joinToString(" · "))
                        Text("From archive.org item ${recording.item}")
                    }
                },
                leadingContent = if (recordings.size > 1) ({ RadioButton(recording == chosen, choose) }) else null,
            )
        }
    }
}

@Composable
fun DownloadRow(item: DownloadItem, waitingForNetwork: Boolean, showEpisode: Boolean = true) {
    val actions = LocalActions.current
    val downloads = actions.app.downloads
    val status = when (item.status) {
        DownloadStatus.COMPLETED -> "Downloaded · ${displaySize(item.bytes)}"
        DownloadStatus.DOWNLOADING -> "Downloading · ${item.percent}%"
        DownloadStatus.QUEUED -> if (waitingForNetwork) "Waiting for a suitable network" else "Waiting"
        DownloadStatus.FAILED -> "Failed: ${item.failure?.message}"
    }
    val play = { actions.play(PlayRequest(item.details.episodeKey, downloadId = item.id)) }
    ListItem(
        modifier = if (showEpisode && item.status == DownloadStatus.COMPLETED) Modifier.clickable(onClickLabel = "Play", onClick = play) else Modifier,
        headlineContent = { if (showEpisode) Text(displayTitle(item.details.title), fontWeight = FontWeight.Bold) else Text(status) },
        supportingContent = if (!showEpisode) null else ({
            Column {
                Text("${item.details.showName} · ${displayDate(item.details.dateText)}")
                Text(status, color = if (item.status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        }),
        trailingContent = {
            Column {
                if (item.status == DownloadStatus.FAILED) TextButton({ downloads.retry(item) }) { Text("Retry") }
                TextButton({ downloads.remove(item.id) }) {
                    Text(if (item.status == DownloadStatus.COMPLETED || item.status == DownloadStatus.FAILED) "Delete" else "Cancel")
                }
            }
        },
    )
}
