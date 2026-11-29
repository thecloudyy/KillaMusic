package com.killa.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.killa.music.ui.components.KText
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.killa.music.LocalContainer
import com.killa.music.ui.components.KIcon
import com.killa.music.ui.components.KTabBar
import com.killa.music.ui.components.TabDestination
import com.killa.music.ui.screens.LibraryScreen
import com.killa.music.ui.screens.MiniPlayer
import com.killa.music.ui.screens.NowPlayingScreen
import com.killa.music.ui.screens.PlayerViewModel
import com.killa.music.ui.screens.PlaylistDetailScreen
import com.killa.music.ui.screens.QueueScreen
import com.killa.music.ui.screens.SearchScreen
import com.killa.music.ui.screens.SettingsScreen
import com.killa.music.ui.theme.LocalKillaColors

private const val ROUTE_SEARCH = "search"
private const val ROUTE_LIBRARY = "library"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_PLAYER = "player"
private const val ROUTE_QUEUE = "queue"
private const val ROUTE_PLAYLIST = "playlist"
private const val ARG_PLAYLIST_ID = "playlistId"

private val tabs = listOf(
    TabDestination(ROUTE_SEARCH, "Search", KIcon.Search),
    TabDestination(ROUTE_LIBRARY, "Library", KIcon.TabLibrary),
    TabDestination(ROUTE_SETTINGS, "Settings", KIcon.TabSettings),
)

@Composable
fun KillaMusicApp() {
    val container = LocalContainer.current
    val colors = LocalKillaColors.current
    val playerVm = containerViewModel { PlayerViewModel(it) }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route

    val onTabRoute = route == ROUTE_SEARCH || route == ROUTE_LIBRARY || route == ROUTE_SETTINGS
    val onPlaylistRoute = route?.startsWith(ROUTE_PLAYLIST) == true
    val showBottomBars = onTabRoute || onPlaylistRoute
    val selectedTab = if (onPlaylistRoute) ROUTE_LIBRARY else route

    BoxWithConstraints(Modifier.fillMaxSize().background(colors.bg)) {
    val wide = maxWidth >= 840.dp
    val navigateTab: (String) -> Unit = { target ->
        navController.navigate(target) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    Row(Modifier.fillMaxSize()) {
    if (wide) {
        Column(Modifier.width(190.dp).fillMaxHeight().background(colors.surface).statusBarsPadding().padding(16.dp)) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(com.killa.music.R.drawable.bird_blue),
                contentDescription = "KillaMusic", modifier = Modifier.size(64.dp).padding(bottom = 12.dp),
            )
            KText("KillaMusic", semibold = true, modifier = Modifier.padding(bottom = 28.dp))
            tabs.forEach { tab ->
                Row(Modifier.fillMaxWidth().clickable { navigateTab(tab.route) }.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(tab.icon.vector, null, tint = if (tab.route == selectedTab) colors.accent else colors.textMuted, modifier = Modifier.size(22.dp))
                    KText(tab.label, modifier = Modifier.padding(start = 12.dp), color = if (tab.route == selectedTab) colors.accent else colors.text)
                }
            }
        }
    }
    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
    Column(Modifier.widthIn(max = 1050.dp).fillMaxSize().imePadding()) {
        Box(Modifier.weight(1f)) {
            NavHost(navController = navController, startDestination = ROUTE_SEARCH) {
                composable(ROUTE_SEARCH) { SearchScreen() }
                composable(ROUTE_LIBRARY) {
                    LibraryScreen(onOpenPlaylist = { id -> navController.navigate("$ROUTE_PLAYLIST/$id") })
                }
                composable(ROUTE_SETTINGS) { SettingsScreen() }
                composable(ROUTE_PLAYER) {
                    NowPlayingScreen(
                        vm = playerVm,
                        onBack = { navController.popBackStack() },
                        onOpenQueue = { navController.navigate(ROUTE_QUEUE) { launchSingleTop = true } },
                    )
                }
                composable(ROUTE_QUEUE) { QueueScreen(onBack = { navController.popBackStack() }) }
                composable(
                    route = "$ROUTE_PLAYLIST/{$ARG_PLAYLIST_ID}",
                    arguments = listOf(navArgument(ARG_PLAYLIST_ID) { type = NavType.StringType }),
                ) { entry ->
                    PlaylistDetailScreen(
                        playlistId = entry.arguments?.getString(ARG_PLAYLIST_ID).orEmpty(),
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }

        if (showBottomBars) {
            MiniPlayer(
                vm = playerVm,
                onOpen = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
            )
            if (!wide) KTabBar(
                tabs = tabs,
                selectedRoute = selectedTab,
                onSelect = { target ->
                    navController.navigate(target) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
            )
        } else {
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
    }
    }
    }

    DialogHost(container.dialogs)
}
