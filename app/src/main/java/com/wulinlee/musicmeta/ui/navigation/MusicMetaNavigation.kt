package com.wulinlee.musicmeta.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

internal object MusicMetaRoute {
    const val MAIN = "main"
}

/**
 * Navigation root for the existing application screen.
 *
 * Phase 1B deliberately keeps the old screen as one destination. This creates
 * the navigation boundary without moving screen state or changing visible UI.
 */
@Composable
internal fun MusicMetaNavigation(
    content: @Composable () -> Unit,
) {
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
            content()
        }
    }
}
