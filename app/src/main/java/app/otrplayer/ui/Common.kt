package app.otrplayer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.otrplayer.AppContainer
import app.otrplayer.data.Episode
import app.otrplayer.data.EpisodeDetails
import app.otrplayer.data.EpisodeState
import app.otrplayer.data.Recording
import app.otrplayer.playback.PlayRequest

/** What the screens can do besides showing things. */
class Actions(
    val app: AppContainer,
    val openShow: (showKey: String) -> Unit,
    val openEpisode: (episodeKey: String) -> Unit,
    val open: (route: String) -> Unit,
    val back: () -> Unit,
    /** Plays an episode, first asking to show notifications if Android requires it. */
    val play: (PlayRequest) -> Unit,
    val download: (List<Pair<EpisodeDetails, Recording>>) -> Unit,
    /** Runs work that must finish even if the user leaves the screen. */
    val launch: (suspend () -> Unit) -> Unit,
)

val LocalActions = staticCompositionLocalOf<Actions> { error("No actions") }

@Composable
fun OtrTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) darkColorScheme(
        primary = Color(0xFFF0BD8B), onPrimary = Color(0xFF482905),
        primaryContainer = Color(0xFF633F1A), onPrimaryContainer = Color(0xFFFFDCBE),
        secondaryContainer = Color(0xFF584331), onSecondaryContainer = Color(0xFFFEDDC5),
    ) else lightColorScheme(
        primary = Color(0xFF7E5530), onPrimary = Color.White,
        primaryContainer = Color(0xFFFFDCBE), onPrimaryContainer = Color(0xFF2D1600),
        secondaryContainer = Color(0xFFFEDDC5), onSecondaryContainer = Color(0xFF291806),
    )
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
fun ScreenBar(title: String, back: Boolean = false, actions: @Composable RowScope.() -> Unit = {}) {
    val goBack = LocalActions.current.back
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (back) IconButton(goBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        },
        actions = actions,
    )
}

@Composable
fun Message(text: String) = Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
    Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Loading() = Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier.padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 4.dp).semantics { heading() },
    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
    color = MaterialTheme.colorScheme.primary,
)

@Composable
fun FavoriteButton(favorite: Boolean, onChange: (Boolean) -> Unit) = IconButton({ onChange(!favorite) }) {
    if (favorite) Icon(Icons.Filled.Favorite, "Remove from favorites", tint = MaterialTheme.colorScheme.primary)
    else Icon(Icons.Filled.FavoriteBorder, "Add to favorites")
}

/** Date and number, such as "Mar 29, 1950 · No. 3". */
fun dateAndNumber(dateText: String, number: Int?) =
    listOfNotNull(displayDate(dateText), number?.let { "No. $it" }).joinToString(" · ")

@Composable
fun EpisodeRow(
    episode: Episode,
    state: EpisodeState?,
    downloaded: Boolean = false,
    showName: Boolean = false,
    note: String? = null,
) {
    val openEpisode = LocalActions.current.openEpisode
    val color = if (episode.playable) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    ListItem(
        modifier = Modifier.clickable { openEpisode(episode.key) },
        headlineContent = {
            Text(displayTitle(episode.title), color = color, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
        supportingContent = {
            Column {
                if (showName) Text(episode.showName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(dateAndNumber(episode.dateText, episode.number))
                if (!episode.playable) Text(displayAvailability(episode.availability))
                val progress = note ?: state?.takeIf { it.positionMs > 0 }?.let { "Stopped at ${displayDuration(it.positionMs)}" }
                if (progress != null) Text(progress, color = MaterialTheme.colorScheme.primary)
            }
        },
        trailingContent = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (downloaded) Icon(Icons.Filled.DownloadDone, "Downloaded", Modifier.size(20.dp))
                if (state?.heard == true) {
                    Icon(Icons.Filled.CheckCircle, "Heard", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
        },
    )
}

/** A record whose episode is no longer in the catalog, shown with the details saved at the time. */
@Composable
fun MissingEpisodeRow(details: EpisodeDetails, note: String? = null, trailing: @Composable (() -> Unit)? = null) = ListItem(
    headlineContent = { Text(displayTitle(details.title), fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis) },
    supportingContent = {
        Column {
            Text(details.showName)
            Text(dateAndNumber(details.dateText, details.number))
            if (note != null) Text(note, color = MaterialTheme.colorScheme.primary)
            Text("No longer in the catalog")
        }
    },
    trailingContent = trailing,
)
