package app.otrplayer

import android.content.Context
import android.os.SystemClock
import app.otrplayer.data.Catalog
import app.otrplayer.data.CatalogInstaller
import app.otrplayer.data.Library
import app.otrplayer.data.SettingsStore
import app.otrplayer.data.UserDatabase
import app.otrplayer.downloads.Downloads
import app.otrplayer.playback.PlaybackProblem
import app.otrplayer.playback.PlayerConnection
import app.otrplayer.playback.ProgressWriter
import app.otrplayer.playback.SleepTimer
import app.otrplayer.playback.TrackResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/** Where the app keeps things and gets audio from. Tests use their own. */
class AppConfig(
    val audioBaseUrl: String = "https://archive.org/download/",
    val userDatabase: String = UserDatabase.NAME,
    val settingsFile: String = SettingsStore.FILE,
    val downloadsName: String = "downloads",
    /** Separates the list of downloads from others in the same database. */
    val downloadIndex: String = "",
    /** Milliseconds since the device started, including sleep. */
    val clock: () -> Long = SystemClock::elapsedRealtime,
    /** Returns the catalog file; null installs the bundled one. */
    val catalogFile: (() -> File)? = null,
)

/** Creates the app's long-lived objects. The activity and the services share one instance. */
class AppContainer(context: Context, val config: AppConfig = AppConfig()) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val installer = CatalogInstaller(context.noBackupFilesDir, BuildConfig.CATALOG_HASH) {
        context.assets.open("catalog.db")
    }
    val settings = SettingsStore(File(context.filesDir, config.settingsFile), scope)
    val userDatabase = UserDatabase.open(context, config.userDatabase)
    val library = Library({ Catalog(config.catalogFile?.invoke() ?: installer.install()) }, userDatabase.dao())
    val downloads by lazy { Downloads(context, config, settings, scope) }

    val progress = ProgressWriter(library, scope)
    val sleepTimer = SleepTimer(config.clock)
    val playbackProblem = MutableStateFlow<PlaybackProblem?>(null)
    val tracks by lazy { TrackResolver(library, downloads, progress, config.audioBaseUrl) }
    val player by lazy { PlayerConnection(context) }
}
