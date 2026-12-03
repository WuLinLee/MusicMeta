package com.wulinlee.musicmeta

import android.content.Context
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Job

/**
 * App-scoped owner for preview playback and global session feedback.
 * Created above NavHost so individual destinations can be replaced without releasing the player.
 */
internal class MusicMetaAppState(context: Context) {
    private val preferences = context.getSharedPreferences("music_meta_settings", Context.MODE_PRIVATE)

    val initialMainTabRoute: String = if (preferences.getString("input_mode", "playlist") == "local") "local" else "playlist"
    val lastPlaylistInputMode: MutableState<String> = mutableStateOf(
        preferences.getString("input_mode", "playlist")?.takeIf { it in setOf("playlist", "liked", "search") } ?: "playlist",
    )
    val destinationTreeUri: MutableState<Uri?> = mutableStateOf(loadSavedDestination(context))
    val activeDownloadDestinationName: MutableState<String> = mutableStateOf(
        destinationTreeUri.value?.let { uri ->
            runCatching { DocumentFile.fromTreeUri(context, uri)?.name }.getOrNull()
        } ?: "下载/-07-MusicMeta（默认）",
    )
    val status = mutableStateOf("输入公开歌单 ID 或链接开始。无需登录网易云账号。")
    val errorReports = mutableStateOf<List<ErrorReportSummary>>(emptyList())

    val floatingOverlayEnabled = mutableStateOf(
        preferences.getBoolean("floating_overlay_enabled", Settings.canDrawOverlays(context)),
    )
    val floatingOverlayDismissedForSession = mutableStateOf(false)
    val floatingLyricsExpandedByDefault = mutableStateOf(
        preferences.getBoolean("floating_lyrics_expanded_by_default", true),
    )
    val floatingLyricsTranslatedByDefault = mutableStateOf(
        preferences.getBoolean("floating_lyrics_translated_by_default", true),
    )
    val floatingLyricsFontSizeSp = mutableStateOf(initialFloatingLyricsFontSize())

    val playbackMode = mutableStateOf(preferences.getInt("playback_mode", 0).coerceIn(0, 2))
    val showNowPlayingSheet = mutableStateOf(false)
    val previewSong = mutableStateOf<FlacSiteSong?>(null)
    val previewCurrentTrack = mutableStateOf<MusicTrack?>(null)
    val previewCurrentPlaylistId = mutableStateOf<Long?>(null)
    val previewNavigationHandler = mutableStateOf<((Int, Boolean) -> Unit)?>(null)
    val previewQueue = mutableStateOf<List<FlacSiteSong>>(emptyList())
    val queuedNextPreview = mutableStateOf<FlacSiteSong?>(null)
    val queuedNextTrack = mutableStateOf<MusicTrack?>(null)
    val queuedNextPlaylistId = mutableStateOf<Long?>(null)
    val queuedNextMode = mutableStateOf<String?>(null)
    val previewCoverUrl = mutableStateOf("")
    val previewLyrics = mutableStateOf("")
    val previewTranslatedLyrics = mutableStateOf("")
    val isPreviewLoading = mutableStateOf(false)
    val isPreviewPlaying = mutableStateOf(false)
    val mediaCurrentLyric = mutableStateOf("")
    val isPreviewLyricsLoading = mutableStateOf(false)
    val showPreviewDetails = mutableStateOf(floatingLyricsExpandedByDefault.value)
    val showTranslatedPreviewLyric = mutableStateOf(floatingLyricsTranslatedByDefault.value)
    val previewPositionMs = mutableStateOf(0)
    val previewDurationMs = mutableStateOf(0)
    val miniPlayerOffset = mutableStateOf(Offset.Zero)
    val fallbackMiniPlayerDismissedForSession = mutableStateOf(false)
    val previewPlayer = mutableStateOf<PreviewPlayer?>(null)
    val playPreviewRef = mutableStateOf<(FlacSiteSong) -> Unit>({})
    val previewPlaybackGeneration = mutableStateOf(0L)
    val previewUrlRetryAttemptedSongKey = mutableStateOf<String?>(null)
    val previewResolveJob = mutableStateOf<Job?>(null)
    val adjacentPreviewSearchJob = mutableStateOf<Job?>(null)

    /** The active destination supplies the command handler; the system bridge stays at the root. */
    val floatingMiniPlayerCommandHandler = mutableStateOf<((String, Int) -> Unit)?>(null)

    private fun initialFloatingLyricsFontSize(): Float {
        val preferenceKey = "floating_lyrics_font_size_sp"
        val migrationKey = "floating_lyrics_font_default_migrated_v147"
        val migrationComplete = preferences.getBoolean(migrationKey, false)
        val storedSize = if (preferences.contains(preferenceKey)) {
            preferences.getFloat(preferenceKey, DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP)
        } else null
        val initialSize = floatingLyricsFontSizeAfterDefaultMigration(storedSize, migrationComplete)
        if (!migrationComplete) {
            val editor = preferences.edit()
                .putBoolean(migrationKey, true)
                .putBoolean("floating_lyrics_font_default_migrated_v137", true)
            if (storedSize == null || storedSize == PREVIOUS_DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP) {
                editor.putFloat(preferenceKey, initialSize)
            }
            editor.apply()
        }
        return initialSize
    }

    fun releasePreviewPlayer() {
        runCatching { previewPlayer.value?.release() }
        previewPlayer.value = null
    }
}
