package com.wulinlee.musicmeta.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.wulinlee.musicmeta.DownloadViewModel
import com.wulinlee.musicmeta.LocalMusicViewModel
import com.wulinlee.musicmeta.MusicSearchViewModel
import com.wulinlee.musicmeta.PlaylistViewModel
import com.wulinlee.musicmeta.PreviewPlayerFactory
import com.wulinlee.musicmeta.MainScreenDestination
import com.wulinlee.musicmeta.MusicMetaAppState
import com.wulinlee.musicmeta.MusicMetaAppStateEffects
import com.wulinlee.musicmeta.FloatingMiniPlayerBridge

internal object MusicMetaRoute {
    const val MAIN = "main"
}

/**
 * Navigation root for the app's only real screen destination.
 *
 * ViewModels and the player factory are Activity-scoped dependencies created by
 * MainActivity. The main destination keeps their existing UI state ownership.
 */
@Composable
internal fun MusicMetaNavigation(
    localMusicViewModel: LocalMusicViewModel,
    playlistViewModel: PlaylistViewModel,
    musicSearchViewModel: MusicSearchViewModel,
    downloadViewModel: DownloadViewModel,
    previewPlayerFactory: PreviewPlayerFactory,
) {
    val context = LocalContext.current
    val appState = remember(context) { MusicMetaAppState(context) }
    val playbackScope = rememberCoroutineScope()
    MusicMetaAppStateEffects(appState = appState, playlistViewModel = playlistViewModel)

    DisposableEffect(appState) {
        FloatingMiniPlayerBridge.onCommand = { command, position ->
            appState.floatingMiniPlayerCommandHandler.value?.invoke(command, position)
        }
        onDispose {
            FloatingMiniPlayerBridge.onCommand = null
            appState.releasePreviewPlayer()
        }
    }

    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = MusicMetaRoute.MAIN,
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None },
    ) {
        composable(route = MusicMetaRoute.MAIN) {
            MainScreenDestination(
                localMusicViewModel = localMusicViewModel,
                playlistViewModel = playlistViewModel,
                musicSearchViewModel = musicSearchViewModel,
                downloadViewModel = downloadViewModel,
                previewPlayerFactory = previewPlayerFactory,
                appState = appState,
                playbackScope = playbackScope,
            )
        }
    }
}
