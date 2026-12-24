package app.otrplayer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import app.otrplayer.ui.OtrPlayerApp
import app.otrplayer.ui.Routes
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var openRoute by mutableStateOf<String?>(null)
    private var askedForNotifications = false

    // Playback and downloads work either way, so the answer needs no handling.
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) openFrom(intent)
        setContent {
            OtrPlayerApp(container, ::askForNotifications, openRoute, onRouteOpened = { openRoute = null })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFrom(intent)
    }

    override fun onStart() {
        super.onStart()
        container.player.connect()
        lifecycleScope.launch { container.downloads.resumeUnfinished() }
    }

    override fun onStop() {
        container.player.disconnect()
        super.onStop()
    }

    private fun openFrom(intent: Intent) {
        openRoute = when {
            intent.getBooleanExtra(OPEN_PLAYER, false) -> Routes.PLAYER
            intent.getBooleanExtra(OPEN_DOWNLOADS, false) -> Routes.DOWNLOADS
            else -> null
        }
    }

    /** Android 13 and later show the playback and download notifications only with permission. */
    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT < 33 || askedForNotifications) return
        askedForNotifications = true
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    companion object {
        const val OPEN_PLAYER = "open_player"
        const val OPEN_DOWNLOADS = "open_downloads"
    }
}
