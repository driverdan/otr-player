package app.otrplayer.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.otrplayer.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object Routes {
    const val LISTENING = "listening"
    const val SHOWS = "shows"
    const val SEARCH = "search"
    const val FAVORITES = "favorites"
    const val DOWNLOADS = "downloads"
    const val PLAYER = "player"
    const val SETTINGS = "settings"
}

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    LISTENING(Routes.LISTENING, "Listening", Icons.Filled.Headphones),
    SHOWS(Routes.SHOWS, "Shows", Icons.Filled.Radio),
    SEARCH(Routes.SEARCH, "Search", Icons.Filled.Search),
    FAVORITES(Routes.FAVORITES, "Favorites", Icons.Filled.Favorite),
    DOWNLOADS(Routes.DOWNLOADS, "Downloads", Icons.Filled.Download),
}

/**
 * The whole interface. [openRoute] is a screen to open from outside, such as from a notification,
 * and [askForNotifications] runs before playing or downloading.
 */
@Composable
fun OtrPlayerApp(
    app: AppContainer,
    askForNotifications: () -> Unit = {},
    openRoute: String? = null,
    onRouteOpened: () -> Unit = {},
    nav: NavHostController = rememberNavController(),
) {
    val ask by rememberUpdatedState(askForNotifications)
    val actions = remember(app, nav) {
        val open = { route: String -> nav.navigate(route) { launchSingleTop = true } }
        Actions(
            app = app,
            openShow = { open("show/$it") },
            openEpisode = { open("episode/$it") },
            open = open,
            back = { nav.popBackStack() },
            play = { ask(); app.player.play(it) },
            download = { ask(); app.downloads.add(it) },
            launch = { work -> app.scope.launch(Dispatchers.Main) { work() } },
        )
    }
    LaunchedEffect(openRoute) {
        if (openRoute != null) {
            actions.open(openRoute)
            onRouteOpened()
        }
    }
    OtrTheme {
        CompositionLocalProvider(LocalActions provides actions) {
            val entry by nav.currentBackStackEntryAsState()
            val route = entry?.destination?.route
            // The tab whose pages are open. Going back can also change it.
            var section by rememberSaveable { mutableStateOf(Tab.LISTENING) }
            LaunchedEffect(route) { Tab.entries.find { it.route == route }?.let { section = it } }
            val playing by app.player.nowPlaying.collectAsStateWithLifecycle()
            Scaffold(
                bottomBar = {
                    if (route != Routes.PLAYER) Column {
                        playing?.let { MiniPlayer(it) }
                        NavigationBar {
                            Tab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = section == tab,
                                    onClick = {
                                        if (section == tab && nav.popBackStack(tab.route, inclusive = false)) return@NavigationBarItem
                                        section = tab
                                        nav.navigate(tab.route) {
                                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(tab.icon, null) },
                                    label = { Text(tab.label, maxLines = 1) },
                                )
                            }
                        }
                    }
                },
                contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
            ) { padding ->
                NavHost(nav, Routes.LISTENING, Modifier.padding(padding)) {
                    composable(Routes.LISTENING) { ListeningScreen() }
                    composable(Routes.SHOWS) { ShowsScreen() }
                    composable(Routes.SEARCH) { SearchScreen() }
                    composable(Routes.FAVORITES) { FavoritesScreen() }
                    composable(Routes.DOWNLOADS) { DownloadsScreen() }
                    composable(Routes.PLAYER) { PlayerScreen() }
                    composable(Routes.SETTINGS) { SettingsScreen() }
                    composable("show/{key}") { ShowScreen(it.arguments?.getString("key").orEmpty()) }
                    composable("episode/{key}") { EpisodeScreen(it.arguments?.getString("key").orEmpty()) }
                }
            }
        }
    }
}
