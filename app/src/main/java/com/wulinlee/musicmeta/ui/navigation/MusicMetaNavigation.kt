package com.wulinlee.musicmeta.ui.navigation

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.createGraph
import androidx.navigation.compose.currentBackStackEntryAsState

internal object MusicMetaMainTab {
    const val PLAYLIST = "playlist"
    const val LOCAL = "local"
    const val SETTINGS = "settings"
}

/**
 * Keep all three top-level pages in the pager's retained composition window.
 *
 * Navigation routes remain the source of truth; the pager is not user-draggable and
 * only positions the already-composed page for the active route. Each page retains
 * its own LazyListState, filter text and lazy item/image composition across tab changes.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MainTabNavigationHost(
    navController: NavHostController,
    startDestination: String,
    modifier: Modifier = Modifier,
    playlistContent: @Composable () -> Unit,
    localContent: @Composable () -> Unit,
    settingsContent: @Composable () -> Unit,
) {
    val graph = remember(navController, startDestination) {
        navController.createGraph(startDestination = startDestination) {
            composable(route = MusicMetaMainTab.PLAYLIST) {}
            composable(route = MusicMetaMainTab.LOCAL) {}
            composable(route = MusicMetaMainTab.SETTINGS) {}
        }
    }
    LaunchedEffect(navController, graph) {
        navController.graph = graph
    }

    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStackEntry?.destination?.route ?: startDestination
    val activePage = when (currentRoute) {
        MusicMetaMainTab.LOCAL -> 1
        MusicMetaMainTab.SETTINGS -> 2
        else -> 0
    }
    val pagerState = rememberPagerState(
        initialPage = when (startDestination) {
            MusicMetaMainTab.LOCAL -> 1
            MusicMetaMainTab.SETTINGS -> 2
            else -> 0
        },
        pageCount = { 3 },
    )
    LaunchedEffect(activePage, pagerState) {
        if (pagerState.currentPage != activePage) {
            pagerState.scrollToPage(activePage)
        }
    }

    HorizontalPager(
        state = pagerState,
        modifier = modifier.fillMaxSize(),
        userScrollEnabled = false,
        beyondViewportPageCount = 2,
        key = { it },
    ) { page ->
        when (page) {
            0 -> playlistContent()
            1 -> localContent()
            else -> settingsContent()
        }
    }
}

/** Root shell owns one player session and one set of Activity-scoped ViewModels. */
@Composable
internal fun MusicMetaNavigation(
    localMusicViewModel: com.wulinlee.musicmeta.LocalMusicViewModel,
    playlistViewModel: com.wulinlee.musicmeta.PlaylistViewModel,
    musicSearchViewModel: com.wulinlee.musicmeta.MusicSearchViewModel,
    downloadViewModel: com.wulinlee.musicmeta.DownloadViewModel,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val appState = androidx.compose.runtime.remember(context) {
        com.wulinlee.musicmeta.MusicMetaAppState(context)
    }
    val playerConnection = androidx.compose.runtime.remember(context) {
        com.wulinlee.musicmeta.PlayerConnection(context)
    }
    androidx.compose.runtime.DisposableEffect(playerConnection) {
        playerConnection.connect()
        onDispose { playerConnection.release() }
    }
    val playbackScope = androidx.compose.runtime.rememberCoroutineScope()
    val tabNavController = androidx.navigation.compose.rememberNavController()
    com.wulinlee.musicmeta.MusicMetaAppStateEffects(
        appState = appState,
        playlistViewModel = playlistViewModel,
        playerConnection = playerConnection,
    )

    androidx.compose.runtime.DisposableEffect(appState) {
        com.wulinlee.musicmeta.FloatingMiniPlayerBridge.onCommand = { command, position ->
            appState.floatingMiniPlayerCommandHandler.value?.invoke(command, position)
        }
        onDispose {
            com.wulinlee.musicmeta.FloatingMiniPlayerBridge.onCommand = null
        }
    }

    com.wulinlee.musicmeta.MainScreenDestination(
        localMusicViewModel = localMusicViewModel,
        playlistViewModel = playlistViewModel,
        musicSearchViewModel = musicSearchViewModel,
        downloadViewModel = downloadViewModel,
        appState = appState,
        playerConnection = playerConnection,
        playbackScope = playbackScope,
        tabNavController = tabNavController,
    )
}
