package app.otrplayer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.otrplayer.data.EpisodeDetails
import app.otrplayer.data.Recording
import app.otrplayer.data.SearchResults
import app.otrplayer.data.Show
import app.otrplayer.data.ShowPage
import app.otrplayer.downloads.DownloadItem
import app.otrplayer.downloads.DownloadStatus
import app.otrplayer.playback.PlayRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@Composable
fun ShowsScreen() {
    val actions = LocalActions.current
    val app = actions.app
    val includeAll by app.settings.settings.collectAsStateWithLifecycle(null)
    val shows by remember {
        app.settings.settings.map { it.showAllShows }.distinctUntilChanged().flatMapLatest(app.library::shows)
    }.collectAsStateWithLifecycle(null)
    Column {
        ScreenBar("Shows")
        FilterChip(
            selected = includeAll?.showAllShows == false,
            onClick = { includeAll?.let { actions.launch { app.settings.setShowAllShows(!it.showAllShows) } } },
            label = { Text("Only shows with audio") },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        val all = shows ?: return@Column Loading()
        LazyColumn(Modifier.fillMaxSize()) {
            items(all, key = { it.show.key }) { (show, heard) -> ShowRow(show, heard) }
        }
    }
}

@Composable
fun ShowRow(show: Show, heard: Int = 0) {
    val openShow = LocalActions.current.openShow
    ListItem(
        modifier = Modifier.clickable { openShow(show.key) },
        headlineContent = { Text(show.name, fontWeight = FontWeight.Bold) },
        supportingContent = {
            Text(
                when {
                    show.playableCount == 0 -> "No audio"
                    heard > 0 -> "%,d of %,d playable heard".format(heard, show.playableCount)
                    else -> "%,d playable".format(show.playableCount)
                }
            )
        },
    )
}

@Composable
fun ShowScreen(showKey: String) {
    val app = LocalActions.current.app
    val loaded by remember(showKey) { app.library.show(showKey).map { Result.success(it) } }.collectAsStateWithLifecycle(null)
    Column {
        val result = loaded
        when {
            result == null -> { ScreenBar("", back = true); Loading() }
            result.getOrNull() == null -> { ScreenBar("", back = true); Message("This show is no longer in the catalog.") }
            else -> ShowContent(result.getOrNull()!!)
        }
    }
}

@Composable
private fun ShowContent(page: ShowPage) {
    val actions = LocalActions.current
    val library = actions.app.library
    val show = page.show
    val favorite by remember(show.key) { library.isFavoriteShow(show.key) }.collectAsStateWithLifecycle(false)
    val downloads by actions.app.downloads.items.collectAsStateWithLifecycle()
    val downloaded = remember(downloads) {
        downloads.values.filter { it.status == DownloadStatus.COMPLETED }.mapTo(HashSet()) { it.details.episodeKey }
    }
    var playableOnly by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var offer by remember { mutableStateOf<List<Pair<EpisodeDetails, Recording>>?>(null) }

    ScreenBar(show.name, back = true) {
        FavoriteButton(favorite) { actions.launch { library.setFavorite(show, it) } }
    }
    val episodes = if (playableOnly) page.episodes.filter { it.episode.playable } else page.episodes
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "header") {
            Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                Text(
                    if (show.playableCount == 0) "%s, none with audio".format(plural(show.episodeCount, "episode"))
                    else "%,d of %,d playable heard · %s in all".format(page.heardCount, show.playableCount, plural(show.episodeCount, "episode"))
                )
                if (show.playableCount > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        page.next?.let { next ->
                            Button({ actions.play(PlayRequest(next.episode.key)) }) {
                                Icon(Icons.Filled.PlayArrow, null)
                                Text(if (page.heardCount == 0 && next.state?.started != true) "Start series" else "Continue series")
                            }
                        }
                        OutlinedButton({
                            scope.launch { offer = notYetDownloaded(page, library.catalog { showRecordings(show.key) }, actions.app.downloads.items.value.values) }
                        }) {
                            Icon(Icons.Filled.Download, null)
                            Text("Download all")
                        }
                    }
                }
                FilterChip(playableOnly, { playableOnly = !playableOnly }, { Text("Only playable") })
            }
        }
        items(episodes, key = { it.episode.key }) { EpisodeRow(it.episode, it.state, it.episode.key in downloaded) }
    }

    offer?.let { missing ->
        val close = { offer = null }
        if (missing.isEmpty()) AlertDialog(
            onDismissRequest = close,
            confirmButton = { TextButton(close) { Text("OK") } },
            text = { Text("Every playable episode is already downloaded or on its way.") },
        ) else AlertDialog(
            onDismissRequest = close,
            title = { Text("Download ${plural(missing.size, "episode")}?") },
            text = { Text("This needs about ${displaySize(missing.sumOf { it.second.size })} of storage.") },
            confirmButton = { TextButton({ close(); actions.download(missing) }) { Text("Download") } },
            dismissButton = { TextButton(close) { Text("Cancel") } },
        )
    }
}

/** The recording to download for each playable episode that has none downloaded or pending. Failed ones are tried again. */
fun notYetDownloaded(
    page: ShowPage, recordings: Map<String, List<Recording>>, downloads: Collection<DownloadItem>,
): List<Pair<EpisodeDetails, Recording>> {
    val kept = downloads.filter { it.status != DownloadStatus.FAILED }.mapTo(HashSet()) { it.id }
    return page.episodes.mapNotNull { (episode, state) ->
        val available = recordings[episode.key] ?: return@mapNotNull null
        if (available.any { it.id in kept }) return@mapNotNull null
        episode.details to available.chosen(state?.recordingItem, state?.recordingFile)
    }
}

/** The recording the user chose, or the default if there is no choice or it is gone. */
fun List<Recording>.chosen(item: String?, file: String?): Recording =
    firstOrNull { it.item == item && it.file == file } ?: first()

@Composable
fun SearchScreen() {
    val app = LocalActions.current.app
    var text by rememberSaveable { mutableStateOf("") }
    var playableOnly by rememberSaveable { mutableStateOf(true) }
    val results by produceState<SearchResults?>(null, text, playableOnly) {
        delay(150) // wait for a pause in typing
        value = if (text.isBlank()) null else app.library.catalog { search(text, playableOnly) }
    }
    Column {
        ScreenBar("Search")
        OutlinedTextField(
            value = text, onValueChange = { text = it }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text("Shows and episode titles") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = { if (text.isNotEmpty()) IconButton({ text = "" }) { Icon(Icons.Filled.Clear, "Clear") } },
        )
        FilterChip(playableOnly, { playableOnly = !playableOnly }, { Text("Only playable") }, Modifier.padding(horizontal = 16.dp))
        val found = results
        when {
            text.isBlank() -> Message("Search for a show or an episode title.")
            found == null -> Unit
            found.shows.isEmpty() && found.episodes.isEmpty() ->
                Message(if (playableOnly) "Nothing playable was found." else "Nothing was found.")
            else -> LazyColumn(Modifier.fillMaxSize()) {
                if (found.shows.isNotEmpty()) item { SectionTitle("Shows") }
                items(found.shows, key = { "show ${it.key}" }) { ShowRow(it) }
                if (found.episodes.isNotEmpty()) item { SectionTitle("Episodes") }
                items(found.episodes, key = { it.key }) { episode ->
                    val state by remember(episode.key) { app.library.state(episode.key) }.collectAsStateWithLifecycle(null)
                    EpisodeRow(episode, state, showName = true)
                }
                if (found.moreEpisodes) item { ListItem({ Text("There are more. Add a word to narrow the search.") }) }
            }
        }
    }
}
