package com.wulinlee.musicmeta.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable

internal object MusicMetaMainTab {
    const val PLAYLIST = "playlist"
    const val LOCAL = "local"
    const val SETTINGS = "settings"
}

/**
 * Three real primary destinations hosted below the state-owning screen shell.
 * The shell stays composed while tabs change, preserving its current filters and callbacks.
 */
@Composable
internal fun MainTabNavigationHost(
    navController: NavHostController,
    startDestination: String,
    modifier: Modifier = Modifier,
    playlistContent: @Composable () -> Unit,
    localContent: @Composable () -> Unit,
    settingsContent: @Composable () -> Unit,
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None },
    ) {
        composable(route = MusicMetaMainTab.PLAYLIST) { playlistContent() }
        composable(route = MusicMetaMainTab.LOCAL) { localContent() }
        composable(route = MusicMetaMainTab.SETTINGS) { settingsContent() }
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
