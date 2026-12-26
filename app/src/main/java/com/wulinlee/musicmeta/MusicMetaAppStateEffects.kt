package com.wulinlee.musicmeta

import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/** Root-lifecycle effects for playback, media controls and the existing overlay service. */
@Composable
internal fun MusicMetaAppStateEffects(
    appState: MusicMetaAppState,
    playlistViewModel: PlaylistViewModel,
    playerConnection: PlayerConnection,
) {
    val context = LocalContext.current
    val folderPreferences = context.getSharedPreferences("music_meta_settings", android.content.Context.MODE_PRIVATE)
    val playlistUiState by playlistViewModel.state.collectAsState()
    val likedPlaylistId = playlistUiState.likedPlaylist?.id

    val floatingOverlayEnabled by appState.floatingOverlayEnabled
    val floatingOverlayDismissedForSession by appState.floatingOverlayDismissedForSession
    val floatingLyricsFontSizeSp by appState.floatingLyricsFontSizeSp
    val playbackMode by appState.playbackMode
    val previewSong by appState.previewSong
    val previewCurrentTrack by appState.previewCurrentTrack
    val previewCurrentPlaylistId by appState.previewCurrentPlaylistId
    val previewCoverUrl by appState.previewCoverUrl
    val previewLyrics by appState.previewLyrics
    val previewTranslatedLyrics by appState.previewTranslatedLyrics
    val isPreviewLoading by appState.isPreviewLoading
    val isPreviewPlaying by appState.isPreviewPlaying
    val mediaCurrentLyric by appState.mediaCurrentLyric
    val showPreviewDetails by appState.showPreviewDetails
    val showTranslatedPreviewLyric by appState.showTranslatedPreviewLyric
    val previewPositionMs by appState.previewPositionMs
    val previewDurationMs by appState.previewDurationMs
    val previewPlaybackGeneration by appState.previewPlaybackGeneration
    val playbackSnapshot by playerConnection.snapshot.collectAsState()

    val mediaNotificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            appState.status.value = "未授予通知权限，通知栏播放卡片可能无法显示。"
        }
    }

    LaunchedEffect(
        floatingOverlayEnabled,
        floatingOverlayDismissedForSession,
        previewSong?.platform,
        previewSong?.id,
        previewPlaybackGeneration,
        playbackSnapshot.mediaId,
        playbackSnapshot.trackId,
        playbackSnapshot.playlistId,
        playbackSnapshot.playlistMode,
        playbackSnapshot.playlistPosition,
        previewCoverUrl,
        previewLyrics,
        previewTranslatedLyrics,
        previewDurationMs,
        previewCurrentTrack?.id,
        previewCurrentPlaylistId,
        likedPlaylistId,
        playbackMode,
        isPreviewPlaying,
        isPreviewLoading,
        showPreviewDetails,
        showTranslatedPreviewLyric,
        floatingLyricsFontSizeSp,
    ) {
        val song = previewSong
        if (floatingOverlayEnabled && !floatingOverlayDismissedForSession && song != null && Settings.canDrawOverlays(context)) {
            val snapshotActive = playbackSnapshot.mediaId == song.platform + ":" + song.id
            val snapshotPlaylistId = playbackSnapshot.playlistId.takeIf { snapshotActive }
            val snapshotMode = playbackSnapshot.playlistMode
                .takeIf { snapshotActive && it in setOf("playlist", "liked") }
            val effectivePlaylistId = if (snapshotActive) snapshotPlaylistId else previewCurrentPlaylistId
            val openMode = when {
                song.platform == "local" -> "local"
                snapshotMode != null -> snapshotMode
                effectivePlaylistId != null && likedPlaylistId == effectivePlaylistId -> "liked"
                effectivePlaylistId != null -> "playlist"
                else -> "search"
            }
            val openTrackId = if (song.platform == "local") {
                song.id
            } else if (snapshotActive) {
                playbackSnapshot.trackId?.toString().orEmpty()
            } else {
                previewCurrentTrack?.id?.toString().orEmpty()
            }
            FloatingMiniPlayerService.showOrUpdate(
                context = context,
                mediaId = song.platform + ":" + song.id,
                coverUrl = previewCoverUrl.ifBlank { song.coverUrl },
                title = song.title,
                artist = song.artist,
                originalLyrics = previewLyrics,
                translatedLyrics = previewTranslatedLyrics,
                durationMs = previewDurationMs,
                positionMs = previewPositionMs,
                isPlaying = isPreviewPlaying,
                isLoading = isPreviewLoading,
                expanded = showPreviewDetails,
                showTranslation = showTranslatedPreviewLyric,
                lyricsFontSizeSp = floatingLyricsFontSizeSp,
                playbackMode = playbackMode,
                openMode = openMode,
                openTrackId = openTrackId,
                openPlaylistId = effectivePlaylistId ?: 0L,
                openPlaylistPosition = playbackSnapshot.playlistPosition.takeIf { snapshotActive } ?: -1,
            )
        } else {
            FloatingMiniPlayerService.stop(context)
        }
    }

    LaunchedEffect(
        floatingOverlayEnabled,
        previewSong?.platform,
        previewSong?.id,
        previewPlaybackGeneration,
        previewPositionMs,
    ) {
        val song = previewSong
        if (floatingOverlayEnabled && !floatingOverlayDismissedForSession && song != null && Settings.canDrawOverlays(context)) {
            FloatingMiniPlayerService.updatePosition(
                context = context,
                mediaId = song.platform + ":" + song.id,
                positionMs = previewPositionMs,
            )
        }
    }

    LaunchedEffect(previewSong?.id, previewPositionMs, previewLyrics, previewTranslatedLyrics, showTranslatedPreviewLyric) {
        val song = previewSong
        if (song == null) {
            appState.mediaCurrentLyric.value = ""
        } else {
            val showingTranslation = showTranslatedPreviewLyric && previewTranslatedLyrics.isNotBlank()
            val activeLyrics = if (showingTranslation) previewTranslatedLyrics else previewLyrics
            val currentLine = currentLyricLine(
                activeLyrics = activeLyrics,
                originalLyrics = previewLyrics,
                positionMs = previewPositionMs + 180,
                isTranslation = showingTranslation,
            )
            if (mediaCurrentLyric != currentLine) appState.mediaCurrentLyric.value = currentLine
        }
    }

    LaunchedEffect(previewSong?.id) {
        if (
            previewSong != null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED &&
            !folderPreferences.getBoolean("media_notification_permission_requested", false)
        ) {
            folderPreferences.edit().putBoolean("media_notification_permission_requested", true).apply()
            mediaNotificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(floatingOverlayEnabled) {
        appState.floatingOverlayDismissedForSession.value = false
        if (floatingOverlayEnabled && !Settings.canDrawOverlays(context)) appState.floatingOverlayEnabled.value = false
    }

    LaunchedEffect(previewSong?.platform, previewSong?.id, floatingOverlayEnabled) {
        appState.fallbackMiniPlayerDismissedForSession.value = false
    }

    LaunchedEffect(playerConnection, previewSong?.platform, previewSong?.id) {
        playerConnection.snapshot.collect { snapshot ->
            val song = appState.previewSong.value
            val expectedMediaId = song?.let { it.platform + ":" + it.id }
            if (expectedMediaId != null && snapshot.mediaId == expectedMediaId) {
                appState.isPreviewPlaying.value = snapshot.isPlaying
                appState.isPreviewLoading.value = snapshot.isLoading
                appState.previewPositionMs.value = snapshot.positionMs
                appState.previewDurationMs.value = snapshot.durationMs
            }
            if (snapshot.connectionError != null) {
                appState.isPreviewLoading.value = false
                appState.isPreviewPlaying.value = false
                appState.isPreviewLyricsLoading.value = false
                appState.status.value = snapshot.connectionError
            }
        }
    }

    LaunchedEffect(playerConnection) {
        var lastNavigationEventId = playerConnection.snapshot.value.navigationEventId
        playerConnection.snapshot.collect { snapshot ->
            if (snapshot.isConnected) {
                appState.playbackMode.value = snapshot.playbackMode
            }
            if (snapshot.navigationEventId > lastNavigationEventId) {
                lastNavigationEventId = snapshot.navigationEventId
                snapshot.navigationFailureSummary
                    ?.takeIf(String::isNotBlank)
                    ?.let { appState.status.value = it }
            }
        }
    }
}
