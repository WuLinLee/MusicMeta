package com.wulinlee.musicmeta

import android.os.Build
import android.provider.Settings
import android.widget.Toast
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
    val previewPlayer by appState.previewPlayer

    val mediaNotificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            Toast.makeText(context, "未授予通知权限时，部分手机可能不在下拉通知栏显示播放卡片；可在系统设置中为音笺开启通知。", Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(
        floatingOverlayEnabled,
        floatingOverlayDismissedForSession,
        previewSong?.platform,
        previewSong?.id,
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
            FloatingMiniPlayerService.showOrUpdate(
                context = context,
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
                openMode = when {
                    song.platform == "local" -> "local"
                    previewCurrentPlaylistId != null && likedPlaylistId == previewCurrentPlaylistId -> "liked"
                    previewCurrentPlaylistId != null -> "playlist"
                    else -> "search"
                },
                openTrackId = if (song.platform == "local") song.id else previewCurrentTrack?.id?.toString().orEmpty(),
                openPlaylistId = previewCurrentPlaylistId ?: 0L,
            )
        } else {
            FloatingMiniPlayerService.stop(context)
        }
    }

    LaunchedEffect(floatingOverlayEnabled, previewSong?.id, previewPositionMs) {
        val song = previewSong
        if (floatingOverlayEnabled && !floatingOverlayDismissedForSession && song != null && Settings.canDrawOverlays(context)) {
            FloatingMiniPlayerService.updatePosition(context, previewPositionMs)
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

    LaunchedEffect(
        previewSong?.id,
        previewSong?.title,
        previewSong?.artist,
        previewCoverUrl,
        previewDurationMs,
        isPreviewPlaying,
        isPreviewLoading,
        floatingOverlayEnabled,
        playbackMode,
    ) {
        val song = previewSong
        if (song == null) {
            MediaPlaybackService.stop(context)
        } else {
            MediaPlaybackService.update(
                context = context,
                title = song.title,
                artist = song.artist,
                coverUri = previewCoverUrl.ifBlank { song.coverUrl },
                durationMs = previewDurationMs,
                positionMs = previewPositionMs,
                isPlaying = isPreviewPlaying,
                isLoading = isPreviewLoading,
                overlayEnabled = floatingOverlayEnabled,
                playbackMode = playbackMode,
            )
        }
    }

    LaunchedEffect(previewSong?.id, previewPositionMs, previewDurationMs) {
        if (previewSong != null) MediaPlaybackService.updatePosition(context, previewPositionMs, previewDurationMs)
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

    LaunchedEffect(previewSong, isPreviewPlaying) {
        while (isPreviewPlaying) {
            val player = previewPlayer
            if (player != null) {
                runCatching {
                    val duration = player.duration
                    if (duration > 0) appState.previewDurationMs.value = duration
                    appState.previewPositionMs.value = player.currentPosition.coerceAtLeast(0)
                }
            }
            kotlinx.coroutines.delay(250)
        }
    }
}
