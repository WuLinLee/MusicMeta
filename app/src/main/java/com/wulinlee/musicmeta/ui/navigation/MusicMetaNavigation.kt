package com.wulinlee.musicmeta.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState

internal object MusicMetaMainTab {
    const val PLAYLIST = "playlist"
    const val LOCAL = "local"
    const val SETTINGS = "settings"
}

/**
 * Keep Navigation as the route source of truth while composing only the active top-level page.
 * Scroll, filter and page state are hoisted above this host, so switching routes preserves them
 * without keeping multiple large LazyColumns and their visible image requests active together.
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
        if (pagerState.currentPage != activePage) pagerState.scrollToPage(activePage)
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Empty destinations still let NavHost own the NavController's lifecycle transitions.
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.fillMaxSize(),
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
        ) {
            composable(route = MusicMetaMainTab.PLAYLIST) {}
            composable(route = MusicMetaMainTab.LOCAL) {}
            composable(route = MusicMetaMainTab.SETTINGS) {}
        }
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = false,
            beyondViewportPageCount = 0,
            key = { it },
        ) { page ->
            when (page) {
                0 -> playlistContent()
                1 -> localContent()
                else -> settingsContent()
            }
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
        (context.applicationContext as com.wulinlee.musicmeta.MusicMetaApplication).playerConnection
    }
    androidx.compose.runtime.DisposableEffect(playerConnection) {
        playerConnection.connect()
        onDispose { }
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
