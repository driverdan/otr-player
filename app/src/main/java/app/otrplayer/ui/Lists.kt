package app.otrplayer.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.otrplayer.data.Backup
import app.otrplayer.data.BackupException
import app.otrplayer.data.Favorites
import app.otrplayer.data.HistoryItem
import app.otrplayer.data.Settings
import app.otrplayer.data.UserData
import app.otrplayer.downloads.DownloadItem
import app.otrplayer.downloads.DownloadStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate

@Composable
fun ListeningScreen() {
    val actions = LocalActions.current
    val library = actions.app.library
    val history by remember { library.history() }.collectAsStateWithLifecycle(null)
    val favorites by remember { library.favorites() }.collectAsStateWithLifecycle(null)
    val list = rememberLazyListState()
    Column {
        ScreenBar("Listening") {
            IconButton({ actions.open(Routes.SETTINGS) }) { Icon(Icons.Filled.Settings, "Settings") }
        }
        val h = history ?: return@Column Loading()
        val f = favorites ?: return@Column Loading()
        if (h.started.isEmpty() && h.played.isEmpty() && h.missing.isEmpty() && f.shows.isEmpty() && f.episodes.isEmpty()) {
            return@Column Message(
                "Episodes you play and your favorites appear here. Choose an episode under Shows to begin, " +
                    "or tap the heart on a show or an episode to add it to your favorites."
            )
        }
        // The list would otherwise hold on to its first entry, leaving a section added above it out of sight.
        Snapshot.withoutReadObservation {
            if (list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0) list.requestScrollToItem(0)
        }
        LazyColumn(Modifier.fillMaxSize(), list) {
            section("Continue listening", h.started) { "Stopped at ${displayDuration(it.state.positionMs)}" }
            favorites(f, actions)
            section("History", h.played) { it.state.lastPlayedAt?.let(::displayPlayedAt) }
            section("No longer in the catalog", h.missing) { "Marked as heard" }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(
    title: String, all: List<HistoryItem>, note: (HistoryItem) -> String?,
) {
    if (all.isEmpty()) return
    item(key = title) { SectionTitle(title) }
    itemsIndexed(all, key = { _, it -> "$title ${it.state.details.episodeKey}" }) { index, it ->
        if (it.episode != null) EpisodeRow(it.episode, it.state, showName = true, note = note(it))
        else MissingEpisodeRow(it.state.details, note(it))
        if (index < all.lastIndex) RowLine()
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.favorites(favorites: Favorites, actions: Actions) {
    val library = actions.app.library
    if (favorites.shows.isEmpty() && favorites.episodes.isEmpty()) item(key = "Favorites") {
        SectionTitle("Favorites")
        Text(
            "Tap the heart on a show or an episode to add it here.",
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (favorites.shows.isNotEmpty()) item(key = "Favorite shows") { SectionTitle("Favorite shows") }
    itemsIndexed(favorites.shows, key = { _, it -> "Favorite show ${it.favorite.showKey}" }) { index, (favorite, show) ->
        if (show != null) ShowRow(show) else ListItem(
            headlineContent = { Text(favorite.name, fontWeight = FontWeight.Bold) },
            supportingContent = { Text("No longer in the catalog") },
            trailingContent = { RemoveButton { actions.launch { library.removeFavoriteShow(favorite.showKey) } } },
        )
        if (index < favorites.shows.lastIndex) RowLine()
    }
    if (favorites.episodes.isNotEmpty()) item(key = "Favorite episodes") { SectionTitle("Favorite episodes") }
    itemsIndexed(favorites.episodes, key = { _, it -> "Favorite episode ${it.favorite.details.episodeKey}" }) { index, (favorite, episode) ->
        if (episode != null) {
            val state by remember(episode.key) { library.state(episode.key) }.collectAsStateWithLifecycle(null)
            EpisodeRow(episode, state, showName = true)
        } else MissingEpisodeRow(favorite.details) {
            RemoveButton { actions.launch { library.setFavorite(favorite.details, false) } }
        }
        if (index < favorites.episodes.lastIndex) RowLine()
    }
}

/** Separates neighboring rows of a section. */
@Composable
private fun RowLine() = HorizontalDivider(Modifier.padding(horizontal = 16.dp).testTag("row line"))

@Composable
private fun RemoveButton(onClick: () -> Unit) = IconButton(onClick) { Icon(Icons.Filled.Delete, "Remove from favorites") }

@Composable
fun DownloadsScreen() {
    val app = LocalActions.current.app
    val downloads = app.downloads
    val items by downloads.items.collectAsStateWithLifecycle()
    val waiting by downloads.waitingForNetwork.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf<Deletion?>(null) }
    var preparing by remember { mutableStateOf<Job?>(null) }
    deleting?.let { deletion ->
        DeleteDialog(deletion, onDismiss = { deleting = null }) {
            deleting = null
            downloads.remove(deletion.items.map { it.id })
        }
    }
    Column {
        ScreenBar("Downloads")
        if (items.isEmpty()) return@Column Message("Nothing is downloaded. Open an episode or a show to download it.")
        val (done, pending) = remember(items) {
            items.values.sortedWith(compareBy({ it.details.showName }, { it.details.dateText }, { it.details.number ?: 0 }))
                .partition { it.status == DownloadStatus.COMPLETED }
        }
        Text("${displaySize(items.values.sumOf { it.bytes })} used", Modifier.padding(horizontal = 16.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            if (pending.isNotEmpty()) item { SectionTitle("In progress") }
            items(pending, key = { it.id }) { DownloadRow(it, waiting) }
            if (done.isNotEmpty()) item {
                DownloadedTitle {
                    // A repeated tap must not open the dialog again after the user has answered it.
                    if (deleting == null && preparing?.isActive != true) preparing = scope.launch {
                        val episodes = app.library.catalog { episodesByKey(done.map { it.details.episodeKey }) }
                        deleting = Deletion(done, done.count { episodes[it.details.episodeKey]?.playable != true })
                    }
                }
            }
            items(done, key = { it.id }) { DownloadRow(it, waiting) }
        }
    }
}

/** The heading of finished downloads. The button goes below it if large text leaves no room beside it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadedTitle(onDeleteAll: () -> Unit) = FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
    SectionTitle("Downloaded", Modifier.alignByBaseline())
    TextButton(onDeleteAll, Modifier.padding(horizontal = 4.dp).alignByBaseline()) { Text("Delete all") }
}

/** Downloads to delete once the user confirms. The catalog no longer offers the episodes of [irreplaceable] of them. */
private class Deletion(val items: List<DownloadItem>, val irreplaceable: Int)

@Composable
private fun DeleteDialog(deletion: Deletion, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val count = deletion.items.size
    val warning = when {
        deletion.irreplaceable == 0 -> ""
        count == 1 -> " This episode can't be downloaded again because the catalog no longer offers it."
        deletion.irreplaceable == 1 -> " 1 of these downloads can't be downloaded again because the catalog no longer offers it."
        else -> " %,d of these downloads can't be downloaded again because the catalog no longer offers them.".format(deletion.irreplaceable)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete ${plural(count, "download")}?") },
        text = {
            Text("This frees ${displaySize(deletion.items.sumOf { it.bytes })}. Your listening history and favorites are kept.$warning")
        },
        confirmButton = { TextButton(onConfirm) { Text("Delete") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun SettingsScreen() {
    val actions = LocalActions.current
    val app = actions.app
    val resolver = LocalContext.current.contentResolver
    val settings by app.settings.settings.collectAsStateWithLifecycle(Settings())
    var message by remember { mutableStateOf<String?>(null) }
    var restoring by remember { mutableStateOf<UserData?>(null) }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) actions.launch {
            message = try {
                app.progress.flush()
                val text = app.library.export()
                withContext(Dispatchers.IO) {
                    (resolver.openOutputStream(uri, "wt") ?: throw IOException()).use { it.write(text.toByteArray()) }
                }
                "Your history and favorites were exported."
            } catch (e: IOException) {
                "The file could not be written."
            }
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) actions.launch {
            try {
                restoring = withContext(Dispatchers.IO) {
                    Backup.read((resolver.openInputStream(uri) ?: throw IOException()).use { String(it.readBytes()) })
                }
            } catch (e: BackupException) {
                message = e.message
            } catch (e: IOException) {
                message = "The file could not be read."
            }
        }
    }

    Column {
        ScreenBar("Settings", back = true)
        SwitchRow("Continue to the next episode", "Play the show's next episode when one ends", settings.continuousPlay) {
            actions.launch { app.settings.setContinuousPlay(it) }
        }
        SwitchRow("Download on mobile data", "Otherwise downloads wait for Wi-Fi", settings.downloadOnMetered) {
            actions.launch { app.settings.setDownloadOnMetered(it) }
        }
        ListItem(
            headlineContent = { Text("Export history and favorites") },
            supportingContent = { Text("Save them to a file you can keep somewhere safe") },
            modifier = Modifier.clickable { export.launch("otr-player-${LocalDate.now()}.json") },
        )
        ListItem(
            headlineContent = { Text("Restore from a file") },
            supportingContent = { Text("Replace the current history and favorites") },
            modifier = Modifier.clickable { import.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
        )
    }
    restoring?.let { data ->
        RestoreDialog(data, onDismiss = { restoring = null }) {
            restoring = null
            actions.launch {
                app.progress.ignoring = true
                app.player.stop()
                app.progress.flush()
                app.library.restore(data)
                message = "Your history and favorites were restored."
            }
        }
    }
    message?.let {
        AlertDialog({ message = null }, { TextButton({ message = null }) { Text("OK") } }, text = { Text(it) })
    }
}

@Composable
fun RestoreDialog(data: UserData, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Replace your history and favorites?") },
    text = {
        Text(
            "The file has records for ${plural(data.states.size, "episode")} and " +
                "${plural(data.favoriteShows.size + data.favoriteEpisodes.size, "favorite")}. " +
                "Everything currently in the app will be replaced."
        )
    },
    confirmButton = { TextButton(onConfirm) { Text("Replace") } },
    dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
)

@Composable
private fun SwitchRow(title: String, note: String, on: Boolean, onChange: (Boolean) -> Unit) = ListItem(
    headlineContent = { Text(title) },
    supportingContent = { Text(note) },
    trailingContent = { Switch(on, null) },
    modifier = Modifier.clickable { onChange(!on) },
)
