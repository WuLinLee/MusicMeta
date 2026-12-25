package com.wulinlee.musicmeta
import android.annotation.SuppressLint
import android.content.Context
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.ClipboardManager
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.provider.MediaStore
import android.provider.DocumentsContract
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.IntentSenderRequest
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wulinlee.musicmeta.ui.theme.MusicMetaTheme
import com.wulinlee.musicmeta.ui.navigation.MusicMetaNavigation
import com.wulinlee.musicmeta.ui.navigation.MainTabNavigationHost
import com.wulinlee.musicmeta.ui.navigation.MusicMetaMainTab
import com.wulinlee.musicmeta.ui.screens.local.localMusicContent
import com.wulinlee.musicmeta.ui.screens.playlist.InlineSourceResultsContent
import com.wulinlee.musicmeta.ui.screens.playlist.playlistInputSections
import com.wulinlee.musicmeta.ui.screens.playlist.sourceSelectionKey
import com.wulinlee.musicmeta.ui.components.CompactMainNavigationBar
import com.wulinlee.musicmeta.ui.components.MainScreenTopBar
import com.wulinlee.musicmeta.ui.components.ClearCacheConfirmationDialog
import com.wulinlee.musicmeta.ui.components.DownloadSettingsDialog
import com.wulinlee.musicmeta.ui.components.DownloadSiteSessionDialog
import com.wulinlee.musicmeta.ui.components.InteractionHelpDialog
import com.wulinlee.musicmeta.ui.screens.playlist.playlistTrackListContent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Accent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Hairline
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Ink
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.PageBackground
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SoftAccent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SurfaceColor
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.documentfile.provider.DocumentFile
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException
import kotlin.math.pow
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.ceil

private const val FLAC_SITE_HOME = "https://flac.music.hi.cn/"
private const val LOCAL_PREVIEW_LOAD_TIMEOUT_MS = 15_000L

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
private data class PreviewPlaybackHistoryEntry(
    val mediaId: String,
    val song: FlacSiteSong,
    val playlistTrack: MusicTrack?,
    val playlistId: Long?,
    val playlistMode: String?,
)

private data class PendingPreviewTrace(
    val mediaId: String,
    val startedAtNanos: Long,
    val service: String,
    val platform: String,
    val sourceType: String,
)

@Composable
internal fun MainScreenDestination(localMusicViewModel: LocalMusicViewModel, playlistViewModel: PlaylistViewModel, musicSearchViewModel: MusicSearchViewModel, downloadViewModel: DownloadViewModel, appState: MusicMetaAppState, playerConnection: PlayerConnection, playbackScope: kotlinx.coroutines.CoroutineScope, tabNavController: NavHostController) {
    val context = LocalContext.current
    LaunchedEffect(context) {
        DiagnosticLog.configure(context)
    }
    val currentTabEntry by tabNavController.currentBackStackEntryAsState()
    val currentMainTab = currentTabEntry?.destination?.route ?: appState.initialMainTabRoute
    val localMusicUiState by localMusicViewModel.state.collectAsState()
    val localMusicTracks = localMusicUiState.tracks
    val isScanningLocalMusic = localMusicUiState.isScanning
    val playlistUiState by playlistViewModel.state.collectAsState()
    val publicPlaylist = playlistUiState.publicPlaylist
    val likedPlaylist = playlistUiState.likedPlaylist
    val pageCache = playlistUiState.pageCache
    val isSyncing = playlistUiState.isSyncing
    val isLoadingPage = playlistUiState.isLoadingPage
    val isFilteringTracks = playlistUiState.isFilteringTracks
    val musicSearchUiState by musicSearchViewModel.state.collectAsState()
    val flacResults = musicSearchUiState.results
    val isSearchingFlac = musicSearchUiState.isSearching
    val downloadUiState by downloadViewModel.state.collectAsState()
    val isResolvingUrl = downloadUiState.isResolvingUrl
    val isDownloading = downloadUiState.isDownloading
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var jumpFieldFocused by remember { mutableStateOf(false) }
    val folderPreferences = remember { context.getSharedPreferences("music_meta_settings", Context.MODE_PRIVATE) }
    remember(folderPreferences) {
        if (folderPreferences.getInt("download_defaults_version", 0) < 4) {
            folderPreferences.edit()
                .remove("destination_tree_uri")
                .putString("quality", "320k")
                .putString("source_platform", "wyy")
                .putString("naming_format", "song_artist")
                .putString("folder_rule", "none")
                .putBoolean("download_lyrics", false)
                .putBoolean("write_audio_tags", true)
                .putBoolean("save_translated_lyrics", true)
                .putBoolean("save_romanization_lyrics", false)
                .putBoolean("save_word_by_word_lyrics", true)
                .putInt("download_defaults_version", 4)
                .apply()
        }
    }
    remember(folderPreferences) {
        if (!folderPreferences.getBoolean("v1_21_overlay_default_migrated", false)) {
            val editor = folderPreferences.edit().putBoolean("v1_21_overlay_default_migrated", true)
            if (Settings.canDrawOverlays(context)) editor.putBoolean("floating_overlay_enabled", true)
            editor.apply()
        }
        if (!folderPreferences.getBoolean("v1_12_naming_default_migrated", false)) {
            val savedNamingFormat = folderPreferences.getString("naming_format", null)
            val editor = folderPreferences.edit()
                .putBoolean("v1_12_naming_default_migrated", true)
            if (savedNamingFormat.isNullOrBlank() || savedNamingFormat == "song_title") {
                editor.putString("naming_format", "song_artist")
            }
            editor.apply()
        }
        if (!folderPreferences.getBoolean("v1_22_source_settings_migrated", false)) {
            val legacyPlatform = MusicSourceConfig.normalizePlatform(
                folderPreferences.getString("source_platform", MusicSourceConfig.DEFAULT_PLATFORM)
            )
            val editor = folderPreferences.edit()
                .putBoolean("v1_22_source_settings_migrated", true)
                .putString("source_provider", MusicSourceConfig.DEFAULT_BACKEND)
            if (folderPreferences.getString("source_platform_gdstudio", null).isNullOrBlank()) {
                editor.putString("source_platform_gdstudio", MusicSourceConfig.DEFAULT_PLATFORM)
            }
            if (folderPreferences.getString("source_platform_flac", null).isNullOrBlank()) {
                editor.putString("source_platform_flac", if (legacyPlatform == "kuwo") "kuwo" else MusicSourceConfig.DEFAULT_PLATFORM)
            }
            if (folderPreferences.getString("source_platform", null) == "wyy") {
                editor.putString("source_platform", MusicSourceConfig.DEFAULT_PLATFORM)
            }
            editor.apply()
        }
    }
    var destinationTreeUri by appState.destinationTreeUri
    val metadataProvider = remember { MetadataProvider() }
    val flacProvider = remember { FlacMusicProvider() }
    val downloadUrlRepository = remember(flacProvider) { DownloadUrlRepository(flacProvider) }
    val playbackLyricsRepository = remember(metadataProvider, flacProvider) {
        PlaybackLyricsRepository(metadataProvider, flacProvider)
    }
    val playbackCoverRepository = remember(metadataProvider, flacProvider) {
        PlaybackCoverRepository(flacProvider, metadataProvider)
    }
    val publicListState = rememberLazyListState()
    val likedListState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val localListState = rememberLazyListState()
    val savedInputMode = folderPreferences.getString("input_mode", "playlist") ?: "playlist"
    var inputMode by remember { mutableStateOf(savedInputMode.takeIf { it in setOf("playlist", "liked", "search", "local") } ?: "playlist") }
    val listState = when (inputMode) {
        "liked" -> likedListState
        "search" -> searchListState
        "local" -> localListState
        else -> publicListState
    }
    var publicCurrentPage by remember { mutableStateOf(folderPreferences.getInt("public_current_page", 1).coerceAtLeast(1)) }
    var likedCurrentPage by remember { mutableStateOf(folderPreferences.getInt("liked_current_page", 1).coerceAtLeast(1)) }
    var localCurrentPage by remember { mutableStateOf(folderPreferences.getInt("local_current_page", 1).coerceAtLeast(1)) }
    val currentPage = when (inputMode) {
        "liked" -> likedCurrentPage
        "local" -> localCurrentPage
        else -> publicCurrentPage
    }
    val setCurrentPage: (Int) -> Unit = { value ->
        val page = value.coerceAtLeast(1)
        when (inputMode) {
            "liked" -> {
                likedCurrentPage = page
                folderPreferences.edit().putInt("liked_current_page", page).apply()
            }
            "local" -> {
                localCurrentPage = page
                folderPreferences.edit().putInt("local_current_page", page).apply()
            }
            else -> {
                publicCurrentPage = page
                folderPreferences.edit().putInt("public_current_page", page).apply()
            }
        }
    }
    // Playlist data is fetched in 100-track batches; the UI now appends batches as the user scrolls.
    val pageSize = 100
    var jumpPageInput by remember { mutableStateOf("1") }
    // Keep the two sources independent: a public playlist ID is not the same as
    // the user ID used to fetch a liked-song list, and both lists remain cached.
    var publicPlaylistInput by remember { mutableStateOf(folderPreferences.getString("last_public_playlist_input", "") ?: "") }
    var likedUserIdInput by remember { mutableStateOf(folderPreferences.getString("last_liked_user_id_input", "") ?: "") }
    var publicFilterText by remember { mutableStateOf("") }
    var likedFilterText by remember { mutableStateOf("") }
    val playlistTabInputMode = if (inputMode == "local") {
        appState.lastPlaylistInputMode.value.takeIf { it in setOf("playlist", "liked", "search") } ?: "playlist"
    } else inputMode
    val playlistTabListState = when (playlistTabInputMode) {
        "liked" -> likedListState
        "search" -> searchListState
        else -> publicListState
    }
    val showBackToTop by remember(currentMainTab, playlistTabListState, localListState) {
        derivedStateOf {
            when (currentMainTab) {
                MusicMetaMainTab.PLAYLIST -> playlistTabListState.firstVisibleItemIndex >= 5
                MusicMetaMainTab.LOCAL -> localListState.firstVisibleItemIndex >= 4
                else -> false
            }
        }
    }
    val playlistTabCurrentPage = if (playlistTabInputMode == "liked") likedCurrentPage else publicCurrentPage
    val playlistTabInput = if (playlistTabInputMode == "liked") likedUserIdInput else publicPlaylistInput
    val playlistTabPlaylist = when (playlistTabInputMode) {
        "liked" -> likedPlaylist
        "search" -> null
        else -> publicPlaylist
    }
    val playlistTabFilterText = if (playlistTabInputMode == "liked") likedFilterText else publicFilterText
    val playlistInput = if (inputMode == "liked") likedUserIdInput else publicPlaylistInput
    val playlist = when (inputMode) {
        "liked" -> likedPlaylist
        "search", "local" -> null
        else -> publicPlaylist
    }
    val filterText = if (inputMode == "liked") likedFilterText else publicFilterText
    val setPlaylistInput: (String) -> Unit = { value ->
        if (inputMode == "liked") {
            val userId = value.filter { it.isDigit() }
            likedUserIdInput = userId
            folderPreferences.edit().putString("last_liked_user_id_input", userId).apply()
        } else {
            publicPlaylistInput = value
            folderPreferences.edit().putString("last_public_playlist_input", value).apply()
        }
    }
    val setFilterText: (String) -> Unit = { value ->
        if (inputMode == "liked") likedFilterText = value else publicFilterText = value
        setCurrentPage(1)
        jumpPageInput = "1"
    }
    var status by appState.status
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(status) {
        val message = status.trim()
        val durationMillis = statusFeedbackDurationMillis(message) ?: return@LaunchedEffect
        val snackbarJob = launch {
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Indefinite)
        }
        delay(durationMillis)
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarJob.cancel()
    }
    var errorReports by appState.errorReports
    val captureError: (String, Throwable) -> Unit = { stage, error ->
        if (!isUserInitiatedCancellation(error)) {
            errorReports = addErrorReportSummary(errorReports, stage, error)
        }
    }
    val copyErrorReport: () -> Unit = {
        val recentOperations = RecentOperationTrace.snapshot()
        if (errorReports.isNotEmpty() || recentOperations.isNotEmpty()) {
            val totalOccurrences = errorReports.sumOf { it.count }
            val appVersion = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
            }.getOrDefault("unknown")
            val report = formatErrorReportSummary(
                entries = errorReports,
                appVersion = appVersion,
                device = Build.MANUFACTURER + " " + Build.MODEL,
                androidVersion = Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")",
                recentOperations = recentOperations,
            )
            runCatching {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("MusicMeta error summary", report))
            }.onSuccess {
                status = "已复制 ${errorReports.size} 类错误（共 ${totalOccurrences} 次）及 ${recentOperations.size} 条操作轨迹。"
            }.onFailure { error ->
                status = "复制失败：" + (error.message ?: "请重试")
            }
        }
    }
    val clearDiagnostics: () -> Unit = {
        RecentOperationTrace.clear()
        errorReports = emptyList()
        status = "已清空错误摘要与最近操作轨迹。"
    }
    val copySongAndArtist: (String, String) -> Unit = { title, artist ->
        val textToCopy = listOf(title.trim(), artist.trim())
            .filter { it.isNotBlank() }
            .joinToString(" - ")
        if (textToCopy.isNotBlank()) {
            runCatching {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("歌曲和艺人", textToCopy))
            }.onSuccess {
                status = "已复制：" + textToCopy
            }.onFailure { error ->
                status = "复制失败：" + (error.message ?: "请重试")
            }
        }
    }
    var selectedTrack by remember { mutableStateOf<MusicTrack?>(null) }
    var batchSelectionMode by remember { mutableStateOf<String?>(null) }
    var selectedPlaylistTrackIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var selectedSourceKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedLocalUris by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDownloadBatchResults by remember { mutableStateOf(false) }
    val downloadBatchState by downloadViewModel.batchState.collectAsState()
    var showLocalTagConfirmation by remember { mutableStateOf(false) }
    var showLocalTagResults by remember { mutableStateOf(false) }
    var pendingLocalTagTracks by remember { mutableStateOf<List<LocalAudioTrack>>(emptyList()) }
    var localTagResults by remember { mutableStateOf<List<LocalTagBatchItemResult>>(emptyList()) }
    var localTagBatchRunning by remember { mutableStateOf(false) }
    var localTagJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var isPreparingPlaylistBatch by remember { mutableStateOf(false) }
    var playlistBatchPreparationJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var sourceProvider by remember {
        mutableStateOf(MusicSourceConfig.normalizeBackend(folderPreferences.getString("source_provider", MusicSourceConfig.DEFAULT_BACKEND)))
    }
    var flacPlatform by remember {
        mutableStateOf(
            MusicSourceConfig.platformForBackend(
                sourceProvider,
                folderPreferences.getString(
                    MusicSourceConfig.platformPreferenceKey(sourceProvider),
                    folderPreferences.getString("source_platform", MusicSourceConfig.DEFAULT_PLATFORM),
                ),
            )
        )
    }
    var selectedQuality by remember { mutableStateOf(folderPreferences.getString("quality", "320k") ?: "320k") }
    var showDownloadSettings by remember { mutableStateOf(false) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var permissionStatusRefresh by remember { mutableStateOf(0) }
    var namingFormat by remember { mutableStateOf(folderPreferences.getString("naming_format", "song_title") ?: "song_title") }
    var downloadLyrics by remember { mutableStateOf(folderPreferences.getBoolean("download_lyrics", false)) }
    var writeAudioTags by remember { mutableStateOf(folderPreferences.getBoolean("write_audio_tags", true)) }
    var saveTranslatedLyrics by remember { mutableStateOf(folderPreferences.getBoolean("save_translated_lyrics", true)) }
    var saveRomanizationLyrics by remember { mutableStateOf(folderPreferences.getBoolean("save_romanization_lyrics", false)) }
    var saveWordByWordLyrics by remember { mutableStateOf(folderPreferences.getBoolean("save_word_by_word_lyrics", true)) }
    var folderRule by remember { mutableStateOf(folderPreferences.getString("folder_rule", "none") ?: "none") }
    val setQuality: (String) -> Unit = { value ->
        selectedQuality = value
        folderPreferences.edit().putString("quality", value).apply()
    }
    val persistSourcePlatform: (String) -> Unit = { value ->
        val platform = MusicSourceConfig.platformForBackend(sourceProvider, value)
        flacPlatform = platform
        folderPreferences.edit()
            .putString("source_platform", platform)
            .putString(MusicSourceConfig.platformPreferenceKey(sourceProvider), platform)
            .apply()
        musicSearchViewModel.clearResults()
    }
    val selectSourceProvider: (String) -> Unit = { value ->
        val backend = MusicSourceConfig.normalizeBackend(value)
        val saved = folderPreferences.getString(MusicSourceConfig.platformPreferenceKey(backend), null)
        val platform = MusicSourceConfig.platformForBackend(backend, saved ?: MusicSourceConfig.DEFAULT_PLATFORM)
        sourceProvider = backend
        flacPlatform = platform
        folderPreferences.edit()
            .putString("source_provider", backend)
            .putString("source_platform", platform)
            .putString(MusicSourceConfig.platformPreferenceKey(backend), platform)
            .apply()
        musicSearchViewModel.clearResults()
    }
    var manualSearchQuery by remember { mutableStateOf("") }
    var manualSourceSearchActive by remember { mutableStateOf(false) }
    var verificationOpen by remember { mutableStateOf(false) }
    var verificationCookieStatus by remember { mutableStateOf("下载站页面尚未加载。") }
    var verificationCookiePollRequest by remember { mutableStateOf(0) }
    var verificationPageLoaded by remember { mutableStateOf(false) }
    val openDownloadSiteSessionPage: () -> Unit = {
        verificationCookieStatus = "正在打开下载站页面…"
        verificationPageLoaded = false
        verificationOpen = true
    }
    var floatingOverlayEnabled by appState.floatingOverlayEnabled
    var floatingOverlayDismissedForSession by appState.floatingOverlayDismissedForSession
    var floatingLyricsExpandedByDefault by appState.floatingLyricsExpandedByDefault
    var floatingLyricsTranslatedByDefault by appState.floatingLyricsTranslatedByDefault
    var floatingLyricsFontSizeSp by appState.floatingLyricsFontSizeSp
    var showInteractionHelp by remember { mutableStateOf(false) }
    var playbackMode by appState.playbackMode
    var showNowPlayingSheet by appState.showNowPlayingSheet
    val cyclePlaybackMode: () -> Unit = {
        playbackMode = (playbackMode + 1) % 3
        folderPreferences.edit().putInt("playback_mode", playbackMode).apply()
        status = "播放模式：" + listOf("顺序播放", "乱序播放", "单曲循环")[playbackMode]
    }
    var localMusicSortMode by remember {
        mutableStateOf(LocalMusicSortMode.fromPreference(folderPreferences.getString("local_music_sort_mode", null)))
    }
    var playlistTrackSortMode by remember {
        mutableStateOf(PlaylistTrackSortMode.fromPreference(folderPreferences.getString("playlist_track_sort_mode", null)))
    }
    var isRestoringCaches by remember { mutableStateOf(true) }
    var didCheckLocalArtworkMigration by remember { mutableStateOf(false) }
    var highlightedPlaylistMode by remember { mutableStateOf("") }
    var highlightedPlaylistTrackId by remember { mutableStateOf<Long?>(null) }
    var highlightedLocalTrackUri by remember { mutableStateOf("") }
    var recentlyPlayedKeys by remember { mutableStateOf<List<String>>(emptyList()) }
    var recentPlaylistPositions by remember { mutableStateOf<Map<String, List<Int>>>(emptyMap()) }
    var previewPlaybackHistory by remember { mutableStateOf<List<PreviewPlaybackHistoryEntry>>(emptyList()) }
    var lastStartedPreviewHistoryEntry by remember { mutableStateOf<PreviewPlaybackHistoryEntry?>(null) }
    var pendingHistoryRestore by remember { mutableStateOf<PreviewPlaybackHistoryEntry?>(null) }
    var skipHistoryPushForMediaId by remember { mutableStateOf<String?>(null) }
    var previewResolveRetryAttemptedSongKey by remember { mutableStateOf<String?>(null) }
    var pendingPreviewTrace by remember { mutableStateOf<PendingPreviewTrace?>(null) }
    var localMusicFilter by remember { mutableStateOf("") }
    var localMusicFolderUri by remember { mutableStateOf(folderPreferences.getString("local_music_tree_uri", null)?.let(Uri::parse)) }
    var previewSong by appState.previewSong
    var pendingPreviewRequestMediaId by remember { mutableStateOf<String?>(null) }
    var previewCurrentTrack by appState.previewCurrentTrack
    var previewCurrentPlaylistId by appState.previewCurrentPlaylistId
    var previewNavigationHandler by appState.previewNavigationHandler
    var previewQueue by appState.previewQueue
    var queuedNextPreview by appState.queuedNextPreview
    var queuedNextTrack by appState.queuedNextTrack
    var queuedNextPlaylistId by appState.queuedNextPlaylistId
    var queuedNextMode by appState.queuedNextMode
    var previewCoverUrl by appState.previewCoverUrl
    var previewLyrics by appState.previewLyrics
    var previewTranslatedLyrics by appState.previewTranslatedLyrics
    var isPreviewLoading by appState.isPreviewLoading
    var isPreviewPlaying by appState.isPreviewPlaying
    var isPreviewLyricsLoading by appState.isPreviewLyricsLoading
    var showPreviewDetails by appState.showPreviewDetails
    var showTranslatedPreviewLyric by appState.showTranslatedPreviewLyric
    val previewPositionState = appState.previewPositionMs
    var previewDurationMs by appState.previewDurationMs
    var fallbackMiniPlayerDismissedForSession by appState.fallbackMiniPlayerDismissedForSession
    val playPreviewRef = appState.playPreviewRef
    var previewPlaybackGeneration by appState.previewPlaybackGeneration
    var previewUrlRetryAttemptedSongKey by appState.previewUrlRetryAttemptedSongKey
    var previewResolveJob by appState.previewResolveJob
    var adjacentPreviewSearchJob by appState.adjacentPreviewSearchJob

    LaunchedEffect(folderPreferences) {
        try {
            val restored = withContext(Dispatchers.IO) {
                MusicMetaPersistence.loadCaches(context, folderPreferences)
            }
            playlistViewModel.restoreCachedData(
                publicPlaylist = restored.publicPlaylist,
                likedPlaylist = restored.likedPlaylist,
                pageCache = restored.pageCache,
            )
            localMusicViewModel.restoreCachedTracks(restored.localTracks)
        } catch (error: Exception) {
            status = "恢复本地缓存失败：" + (error.message ?: "可重新同步歌单或扫描本地音乐")
            captureError("恢复本地缓存", error)
        } finally {
            isRestoringCaches = false
        }
    }

    LaunchedEffect(localMusicViewModel) {
        localMusicViewModel.events.collect { event ->
            when (event) {
                is LocalMusicEvent.ScanCompleted -> {
                    if (batchSelectionMode == "local") {
                        batchSelectionMode = null
                        selectedLocalUris = emptySet()
                    }
                    folderPreferences.edit().putInt("local_artwork_migration_version", 2).apply()
                    localCurrentPage = 1
                    folderPreferences.edit().putInt("local_current_page", 1).apply()
                    jumpPageInput = "1"
                    status = "本地音乐扫描完成，共 " + event.trackCount + " 首；下次启动会自动恢复。"
                }
                is LocalMusicEvent.ScanFailed -> {
                    status = "扫描本地音乐失败：" + (event.error.message ?: "请检查文件夹权限")
                    captureError("扫描本地音乐", event.error)
                }
            }
        }
    }

    LaunchedEffect(playlistViewModel) {
        playlistViewModel.events.collect { event ->
            when (event) {
                is PlaylistEvent.SyncCompleted -> {
                    selectedTrack = null
                    selectedPlaylistTrackIds = emptySet()
                    selectedSourceKeys = emptySet()
                    batchSelectionMode = null
                    musicSearchViewModel.clearResults()
                    setCurrentPage(1)
                    jumpPageInput = "1"
                    manualSourceSearchActive = false
                    setFilterText("")
                    scope.launch { listState.scrollToItem(0) }
                    status = "已读取歌单信息，共 " + event.playlist.totalTrackCount +
                        " 首；向下滚动可自动加载更多歌曲。"
                }
                is PlaylistEvent.SyncFailed -> {
                    val detail = event.error.message?.takeIf { it.isNotBlank() } ?: "网络或接口暂不可用"
                    status = "同步失败：" + detail
                    captureError("同步公开歌单", event.error)
                }
                is PlaylistEvent.FilterProgress -> {
                    if (inputMode == event.mode && playlist?.id == event.playlistId && filterText.trim() == event.query) {
                        status = "正在搜索整份歌单：已检查 " + event.checkedCount +
                            " / " + event.totalCount + " 首……"
                    }
                }
                is PlaylistEvent.FilterCompleted -> {
                    if (inputMode == event.mode && playlist?.id == event.playlistId && filterText.trim() == event.query) {
                        status = "全歌单筛选完成：找到 " + event.matchCount + " 首匹配歌曲。"
                    }
                }
                is PlaylistEvent.FilterFailed -> {
                    if (inputMode == event.mode && playlist?.id == event.playlistId && filterText.trim() == event.query) {
                        val detail = event.error.message?.takeIf { it.isNotBlank() } ?: "网络或接口暂不可用"
                        status = "全歌单筛选未完成：" + detail + "。已加载的匹配结果仍可查看。"
                        captureError("全歌单筛选", event.error)
                    }
                }
                is PlaylistEvent.CachePersistenceFailed -> {
                    status = "保存歌单缓存失败：" + (event.error.message ?: "请稍后重试")
                    captureError("保存歌单缓存", event.error)
                }
            }
        }
    }

    val localFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            localMusicFolderUri = uri
            folderPreferences.edit().putString("local_music_tree_uri", uri.toString()).apply()
            permissionStatusRefresh++
        }.onFailure { captureError("选择本地音乐文件夹", it) }
    }
    val startLocalMusicScan: () -> Unit = {
        localMusicViewModel.scan(localMusicFolderUri)
    }
    val runtimePermissions = runtimePermissionRequirements(Build.VERSION.SDK_INT)
    val audioReadPermission = runtimePermissions.audioReadPermission
    val notificationPermission = runtimePermissions.notificationsPermission
    val localAudioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionStatusRefresh++
        if (granted) startLocalMusicScan()
        else status = "未授予读取音频权限；仍可在设置中选择一个音乐文件夹扫描。"
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionStatusRefresh++
        if (!granted) status = "未授予通知权限；下载完成通知可能无法显示。"
    }
    val appPermissionSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        permissionStatusRefresh++
    }
    val scanLocalMusic: () -> Unit = {
        if (localMusicFolderUri != null ||
            ContextCompat.checkSelfPermission(context, audioReadPermission) == PackageManager.PERMISSION_GRANTED
        ) {
            startLocalMusicScan()
        } else {
            localAudioPermissionLauncher.launch(audioReadPermission)
        }
    }
    LaunchedEffect(isRestoringCaches) {
        if (!isRestoringCaches && !didCheckLocalArtworkMigration) {
            didCheckLocalArtworkMigration = true
            val migrationVersion = folderPreferences.getInt("local_artwork_migration_version", 0)
            val audioPermission = audioReadPermission
            val hasTreePermission = localMusicFolderUri != null &&
                context.contentResolver.persistedUriPermissions.any {
                    it.uri == localMusicFolderUri && it.isReadPermission
                }
            val hasMediaPermission = ContextCompat.checkSelfPermission(
                context,
                audioPermission,
            ) == PackageManager.PERMISSION_GRANTED
            if (migrationVersion < 2 && localMusicTracks.isNotEmpty() && (hasTreePermission || hasMediaPermission)) {
                // Refresh older cache entries to include file modification timestamps.
                scanLocalMusic()
            }
        }
    }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        permissionStatusRefresh++
        if (Settings.canDrawOverlays(context)) {
            floatingOverlayEnabled = true
            folderPreferences.edit().putBoolean("floating_overlay_enabled", true).apply()
            status = "悬浮窗权限已开启；试听时会显示在其他应用上方。"
        } else {
            if (floatingOverlayEnabled) {
                floatingOverlayEnabled = false
                folderPreferences.edit().putBoolean("floating_overlay_enabled", false).apply()
                FloatingMiniPlayerService.stop(context)
            }
            status = "未授予悬浮窗权限，播放器仍可在应用内使用。"
        }
    }

    val destinationPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
                folderPreferences.edit().putString("destination_tree_uri", uri.toString()).apply()
                destinationTreeUri = uri
                permissionStatusRefresh++
                val folderName = runCatching { DocumentFile.fromTreeUri(context, uri)?.name }.getOrNull()
                    ?: "所选文件夹"
                status = "保存目录已设置为：" + folderName
            } catch (error: Exception) {
                status = "系统未允许长期访问该文件夹，请重新选择一个普通文件夹。"
                captureError("选择保存目录", error)
            }
        }
    }
    @Suppress("DEPRECATION")
    fun requestedPermissionsForThisApp(): Set<String> {
        val packageInfo = if (Build.VERSION.SDK_INT >= 33) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
            )
        } else {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        }
        return packageInfo.requestedPermissions?.toSet().orEmpty()
    }
    val requestedAppPermissions = remember(permissionStatusRefresh) {
        requestedPermissionsForThisApp()
    }
    val systemManagedPermissionItems = systemManagedPermissionRequirements(
        requestedAppPermissions,
        Build.VERSION.SDK_INT,
    ).map { requirement ->
        PermissionRequirementItem(
            title = requirement.title,
            description = requirement.description,
            status = "系统管理",
            actionLabel = "无需手动开启",
            actionEnabled = false,
            onClick = {},
        )
    }
    val audioPermissionGranted = remember(permissionStatusRefresh) {
        ContextCompat.checkSelfPermission(context, audioReadPermission) == PackageManager.PERMISSION_GRANTED
    }
    val overlayPermissionGranted = remember(permissionStatusRefresh) {
        Settings.canDrawOverlays(context)
    }
    val notificationPermissionGranted = remember(permissionStatusRefresh) {
        notificationPermission == null ||
            ContextCompat.checkSelfPermission(context, notificationPermission) == PackageManager.PERMISSION_GRANTED
    }
    val persistedTreePermissions = remember(permissionStatusRefresh) {
        context.contentResolver.persistedUriPermissions.toList()
    }
    val localFolderPermissionStatus = when {
        localMusicFolderUri == null -> "未单独指定"
        persistedTreePermissions.any { it.uri == localMusicFolderUri && it.isReadPermission } -> "已授权"
        else -> "需要重新授权"
    }
    val destinationFolderPermissionStatus = when {
        destinationTreeUri == null -> "使用默认目录"
        persistedTreePermissions.any { it.uri == destinationTreeUri && it.isWritePermission } -> "已授权"
        else -> "需要重新授权"
    }
    val permissionRequirements = listOf(
        PermissionRequirementItem(
            title = "查看系统中的全部权限",
            description = "打开这台手机的 Android 应用信息页，查看音笺当前申请的权限、已允许和未允许项目。",
            status = "系统权限详情",
            actionLabel = "打开手机权限页面",
            actionEnabled = true,
            onClick = {
                appPermissionSettingsLauncher.launch(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                )
            },
        ),
        PermissionRequirementItem(
            title = "音乐与音频读取",
            description = if (Build.VERSION.SDK_INT >= 33) {
                "读取系统音乐库中的歌曲。未授权时，仍可通过选择本地音乐文件夹访问该文件夹。"
            } else {
                "读取设备音乐库；Android 12 及以下使用旧版存储读取权限。"
            },
            status = if (audioPermissionGranted) "已授权" else "未授权",
            actionLabel = if (audioPermissionGranted) "已开启" else "点击开启读取权限",
            actionEnabled = !audioPermissionGranted,
            onClick = {
                val requestedBefore = folderPreferences.getBoolean("audio_permission_requested", false)
                val shouldShowRationale = (context as? Activity)
                    ?.shouldShowRequestPermissionRationale(audioReadPermission) == true
                if (shouldOpenAppPermissionSettings(audioPermissionGranted, requestedBefore, shouldShowRationale)) {
                    appPermissionSettingsLauncher.launch(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                    )
                } else {
                    folderPreferences.edit().putBoolean("audio_permission_requested", true).apply()
                    localAudioPermissionLauncher.launch(audioReadPermission)
                }
            },
        ),
        PermissionRequirementItem(
            title = "悬浮窗（显示在其他应用上层）",
            description = "仅在使用桌面悬浮播放器时需要；不会影响应用内播放。",
            status = if (overlayPermissionGranted) "已授权" else "未授权",
            actionLabel = if (overlayPermissionGranted) "已开启" else "打开系统悬浮窗设置",
            actionEnabled = !overlayPermissionGranted,
            onClick = {
                overlayPermissionLauncher.launch(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}"),
                    ),
                )
            },
        ),
        PermissionRequirementItem(
            title = "通知权限",
            description = "用于显示下载完成等任务通知；媒体播放控制卡片由系统媒体会话管理。",
            status = when {
                notificationPermission == null -> "系统无需单独授权"
                notificationPermissionGranted -> "已授权"
                else -> "未授权"
            },
            actionLabel = when {
                notificationPermission == null -> "无需操作"
                notificationPermissionGranted -> "已开启"
                else -> "点击开启通知权限"
            },
            actionEnabled = notificationPermission != null && !notificationPermissionGranted,
            onClick = {
                val permission = notificationPermission
                if (permission != null) {
                    val requestedBefore = folderPreferences.getBoolean("notification_permission_requested", false)
                    val shouldShowRationale = (context as? Activity)
                        ?.shouldShowRequestPermissionRationale(permission) == true
                    if (shouldOpenAppPermissionSettings(notificationPermissionGranted, requestedBefore, shouldShowRationale)) {
                        appPermissionSettingsLauncher.launch(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                        )
                    } else {
                        folderPreferences.edit().putBoolean("notification_permission_requested", true).apply()
                        notificationPermissionLauncher.launch(permission)
                    }
                }
            },
        ),
        PermissionRequirementItem(
            title = "本地音乐文件夹访问",
            description = "通过系统文件夹选择器授权单个目录；未指定目录时可直接使用系统音乐库。",
            status = localFolderPermissionStatus,
            actionLabel = "管理本地音乐文件夹",
            actionEnabled = true,
            onClick = { showDownloadSettings = true },
        ),
        PermissionRequirementItem(
            title = "下载保存目录访问",
            description = "自定义保存目录使用系统文件夹授权；没有选择时使用应用默认目录。",
            status = destinationFolderPermissionStatus,
            actionLabel = "管理下载保存目录",
            actionEnabled = true,
            onClick = { showDownloadSettings = true },
        ),
        PermissionRequirementItem(
            title = "管理所有文件",
            description = "当前版本不需要全盘文件管理权限。应用使用音频媒体权限、MediaStore 和你选择的文件夹访问音乐与下载目录。",
            status = "无需授权",
            actionLabel = "不需要开启",
            actionEnabled = false,
            onClick = {},
        ),
        PermissionRequirementItem(
            title = "本地歌曲标签写入",
            description = "修改标签时由 Android 按操作弹出系统确认，不需要长期授予额外的全盘写入权限。",
            status = "按操作确认",
            actionLabel = "系统会在需要时提示",
            actionEnabled = false,
            onClick = {},
        ),
    ) + systemManagedPermissionItems

    val destinationFolderName = remember(destinationTreeUri) {
        destinationTreeUri?.let { uri ->
            runCatching { DocumentFile.fromTreeUri(context, uri)?.name }.getOrNull()
        } ?: "下载/-07-MusicMeta（默认）"
    }

    var activeDownloadDestinationName by appState.activeDownloadDestinationName

    LaunchedEffect(downloadUiState.progressMessage) {
        downloadUiState.progressMessage?.let { status = it }
    }

    LaunchedEffect(downloadViewModel) {
        downloadViewModel.events.collect { event ->
            when (event) {

                is DownloadEvent.MetadataWarning -> captureError("获取封面或歌词", event.error)
                is DownloadEvent.TaskQueued -> {
                    if (!event.isBatch) {
                        status = "已将《" + event.title + "》加入后台下载队列；离开页面后仍会继续。"
                        manualSourceSearchActive = false
                    }
                }
                is DownloadEvent.TaskFinished -> {
                    when (event.stage) {
                        DownloadTaskStage.COMPLETED -> {
                            if (!event.isBatch) {
                                val location = event.savedLocation ?: "音乐目录"
                                status = "下载完成：《${event.title}》已保存至$location。"
                                musicSearchViewModel.clearResults()
                                selectedTrack = null
                            }
                        }
                        DownloadTaskStage.CANCELLED -> {
                            if (!event.isBatch) status = "后台下载已取消：" + event.title
                        }
                        else -> {
                            if (!event.isBatch) {
                                status = "后台下载失败：" + event.title + "（" +
                                    (event.errorCategory ?: DownloadTaskErrorCategory.UNKNOWN) + "）"
                            }
                        }
                    }
                }
                is DownloadEvent.SourceResolved -> {
                    manualSourceSearchActive = false
                    if (event.usedGdStudio) status = "本次由 GD Studio 解析下载地址。"
                }
                is DownloadEvent.ResolutionFailed -> {
                    val detail = event.error.message?.takeIf { it.isNotBlank() } ?: "音源服务暂不可用"
                    status = "解析下载地址失败：" + detail
                    captureError("解析下载地址", event.error)
                    if (shouldOpenFlacSessionPage(detail, sourceProvider)) openDownloadSiteSessionPage()
                }
                is DownloadEvent.Failed -> {
                    val detail = event.error.message?.takeIf { it.isNotBlank() } ?: "未知错误"
                    status = "下载或保存失败：" + detail
                    captureError("下载或保存歌曲", event.error)
                }
                is DownloadEvent.Completed -> {
                    val result = event.result
                    status = buildString {
                        append("已保存到 ")
                        append(activeDownloadDestinationName)
                        if (!result.subfolderName.isNullOrBlank()) append("/").append(result.subfolderName)
                        append("：")
                        append(result.outputFileName)
                        if (result.track != null) {
                            append(" · ")
                            append(if (result.writeAudioTags && result.coverAvailable && result.tagWriteSucceeded) "已写入封面" else "未嵌入封面")
                            append(" · ")
                            append(result.lyricSummary)
                            if (result.sidecarLyricsAttempted) {
                                append(if (result.sidecarWriteSucceeded) " · 已保存 .lrc" else " · .lrc 保存失败")
                            }
                            if (result.writeAudioTags && !result.tagWriteSucceeded) append(" · 标签写入失败")
                        }
                    }
                    musicSearchViewModel.clearResults()
                    selectedTrack = null
                }
            }
        }
    }

    val busy = isRestoringCaches || isSyncing || isLoadingPage || isSearchingFlac || isResolvingUrl || isDownloading || downloadBatchState.isRunning || localTagBatchRunning || isPreparingPlaylistBatch

    val syncPlaylist: () -> Unit = {
        focusManager.clearFocus()
        val input = playlistInput.trim()
        if (input.isBlank()) {
            status = if (inputMode == "liked") "请输入网易云用户 ID。" else "先粘贴网易云公开歌单链接或 ID。"
        } else if (busy) {
            status = "当前任务还没完成，请稍候。"
        } else {
            status = "正在读取歌单信息……"
            playlistViewModel.syncPlaylist(inputMode, input)
        }
    }

    val searchTrackSource: (MusicTrack, Boolean) -> Unit = { track, playFirstMatch ->
        focusManager.clearFocus()
        if (busy) {
            status = "当前任务还没完成，请稍候。"
        } else {
            selectedTrack = track
            manualSourceSearchActive = false
            val keyword = listOf(track.title, track.artists).filter { it.isNotBlank() }.joinToString(" ")
            musicSearchViewModel.clearResults()
            status = "正在为《" + track.title + "》查找音源……"
            scope.launch {
                try {
                    val cookie = readFlacSiteCookieHeader()
                    val results = musicSearchViewModel.search(
                        MusicSearchRequest(
                            keyword = keyword,
                            platform = flacPlatform,
                            backend = sourceProvider,
                            cookie = cookie,
                            userAgent = fallbackUserAgent,
                            fallbackKeyword = track.title,
                        ),
                    ).await()
                    val match = bestFlacTrackMatch(track, results)
                    if (playFirstMatch && match != null) {
                        playPreviewRef.value(match.song)
                        status = "正在播放《" + track.title + "》的匹配版本（" + match.basis.label + "）。"
                    } else {
                        status = when {
                            results.isEmpty() -> "没有找到匹配音源。可以切换音源，或检查歌名后重试。"
                            playFirstMatch -> "找到 " + results.size + " 个候选版本，但无法可靠确认唯一匹配项，已停止自动播放。请核对歌名、歌手和专辑后手动选择。"
                            else -> "找到 " + results.size + " 个候选版本，请核对歌手和专辑后下载。"
                        }
                    }
                    scope.launch {
                        val rowIndex = listState.layoutInfo.visibleItemsInfo
                            .firstOrNull { it.key == "track-" + track.id }?.index
                        if (rowIndex != null) listState.animateScrollToItem(rowIndex)
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    if (isGdStudioNoCandidatesError(error)) {
                        status = "GD Studio 暂无《${track.title}》的候选音源。可尝试仅用歌名搜索，或切换音乐平台 / API 服务后重试。"
                    } else {
                        val detail = error.message?.takeIf { it.isNotBlank() } ?: "音源服务暂不可用"
                        status = "搜索失败：" + detail
                        captureError("搜索音源", error)
                        if (shouldOpenFlacSessionPage(detail, sourceProvider)) {
                            openDownloadSiteSessionPage()
                        }
                    }
                }
            }
        }
    }

    val queueTrackForNext: (MusicTrack) -> Unit = { track ->
        if (isSearchingFlac || isResolvingUrl || isDownloading || isPreviewLoading) {
            status = "当前歌曲或音源正在准备，请稍候再排队。"
        } else {
            val requestedMode = inputMode
            val requestedPlaylistId = playlist?.id.takeIf { requestedMode == "playlist" || requestedMode == "liked" }
            scope.launch {
                try {
                    val cookie = readFlacSiteCookieHeader()
                    val matches = musicSearchViewModel.search(
                        MusicSearchRequest(
                            keyword = listOf(track.title, track.artists).filter { it.isNotBlank() }.joinToString(" "),
                            platform = flacPlatform,
                            backend = sourceProvider,
                            cookie = cookie,
                            userAgent = fallbackUserAgent,
                            fallbackKeyword = track.title,
                        ),
                    ).await()
                    val match = bestFlacTrackMatch(track, matches)
                    if (match == null) {
                        if (matches.isNotEmpty()) {
                            selectedTrack = track
                            manualSourceSearchActive = false
                        }
                        status = when {
                            matches.isEmpty() -> "没有找到《${track.title}》的可用音源，未加入下一首。"
                            else -> "找到 ${matches.size} 个候选版本，但无法可靠确认《${track.title}》对应的唯一版本，未加入下一首。请在下方候选列表中手动选择。"
                        }
                    } else {
                        manualSourceSearchActive = false
                        val currentSong = previewSong
                        val currentKey = currentSong?.let { it.platform + ":" + it.id }
                        val currentPlaybackState = playerConnection.snapshot.value.playbackState
                        if (
                            currentSong == null ||
                            currentKey == null ||
                            !playerConnection.isCurrent(currentKey) ||
                            currentPlaybackState == androidx.media3.common.Player.STATE_IDLE ||
                            currentPlaybackState == androidx.media3.common.Player.STATE_ENDED
                        ) {
                            selectedTrack = track
                            previewCurrentTrack = track
                            previewCurrentPlaylistId = requestedPlaylistId
                            status = "当前没有正在播放的歌曲，立即开始播放《${track.title}》（${match.basis.label}）。"
                            playPreviewRef.value(match.song)
                        } else {
                            status = "已确认《${track.title}》的唯一匹配版本，正在解析下一首试听地址……"
                            val queueCookie = readFlacSiteCookieHeader()
                            val (nextAudioUrl, usedGdStudio) = withContext(Dispatchers.IO) {
                                downloadUrlRepository.resolveDownloadUrl(
                                    song = match.song,
                                    format = PREVIEW_AUDIO_FORMAT,
                                    bitrate = PREVIEW_AUDIO_BITRATE,
                                    cookie = queueCookie,
                                    userAgent = fallbackUserAgent,
                                )
                            }
                            if (previewSong?.let { it.platform + ":" + it.id } != currentKey || !playerConnection.isCurrent(currentKey)) {
                                status = "当前播放曲目已变化，未覆盖新的下一首排队请求。"
                                return@launch
                            }
                            val nextReferer = if (usedGdStudio) "https://music.gdstudio.xyz/" else FLAC_SITE_HOME
                            val nextHeaders = mutableMapOf(
                                "User-Agent" to fallbackUserAgent,
                                "Referer" to nextReferer,
                            )
                            if (!queueCookie.isNullOrBlank() && !usedGdStudio) {
                                nextHeaders["Cookie"] = queueCookie
                            }
                            val nextSongKey = match.song.platform + ":" + match.song.id
                            val nextPlaybackItem = Media3PlaybackItem(
                                mediaId = nextSongKey,
                                uri = nextAudioUrl,
                                sourceKey = nextSongKey,
                                title = match.song.title,
                                artist = match.song.artist,
                                album = match.song.album,
                                coverUrl = preferPlaylistTrackCover(match.song, track.coverUrl).coverUrl,
                                durationMs = match.song.durationMs.coerceAtLeast(0L),
                                platform = match.song.platform,
                                requestHeaders = nextHeaders,
                                playlistMode = requestedMode,
                                playlistId = requestedPlaylistId,
                                trackId = track.id,
                                retryCount = if (previewUrlRetryAttemptedSongKey == nextSongKey) {
                                    MAX_AUTOMATIC_PREVIEW_URL_RETRIES
                                } else 0,
                            )
                            if (!playerConnection.queueNext(nextPlaybackItem)) {
                                throw IOException("播放服务尚未准备好，无法提交下一首排队请求。")
                            }
                            queuedNextPreview = match.song
                            queuedNextTrack = track
                            queuedNextPlaylistId = requestedPlaylistId
                            queuedNextMode = requestedMode
                            status = "已将《${track.title}》排入下一首，当前歌曲结束后播放。"
                        }
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    status = "为《${track.title}》排入下一首失败：" + (error.message?.takeIf { it.isNotBlank() } ?: "请稍后重试")
                    captureError("下一首排队", error)
                }
            }
        }
    }

    val queueLocalTrackForNext: (LocalAudioTrack, List<LocalAudioTrack>) -> Unit = { track, tracks ->
        val nextItem = FlacSiteSong(track.uri.toString(), "local", track.title, track.artist, track.album, "", track.durationMs.toString(), track.coverUri)
        previewQueue = tracks.map { FlacSiteSong(it.uri.toString(), "local", it.title, it.artist, it.album, "", it.durationMs.toString(), it.coverUri) }
        if (isPreviewLoading || isSearchingFlac || isResolvingUrl || isDownloading) {
            status = "当前歌曲或音源正在准备，请稍候再排队。"
        } else if (
            previewSong == null ||
            !playerConnection.isCurrent(previewSong?.let { it.platform + ":" + it.id }.orEmpty()) ||
            playerConnection.snapshot.value.playbackState == androidx.media3.common.Player.STATE_IDLE ||
            playerConnection.snapshot.value.playbackState == androidx.media3.common.Player.STATE_ENDED
        ) {
            selectedTrack = null
            previewCurrentTrack = null
            previewCurrentPlaylistId = null
            status = "当前没有正在播放的歌曲，立即开始播放本地歌曲《${track.title}》。"
            playPreviewRef.value(nextItem)
        } else {
            val nextKey = nextItem.platform + ":" + nextItem.id
            val nextPlaybackItem = Media3PlaybackItem(
                mediaId = nextKey,
                uri = track.uri.toString(),
                sourceKey = nextKey,
                title = track.title,
                artist = track.artist,
                album = track.album,
                coverUrl = track.coverUri,
                durationMs = track.durationMs.coerceAtLeast(0L),
                platform = "local",
            )
            if (playerConnection.queueNext(nextPlaybackItem)) {
                queuedNextPreview = nextItem
                queuedNextTrack = null
                queuedNextPlaylistId = null
                queuedNextMode = "local"
                status = "已将本地歌曲《${track.title}》排入下一首，当前歌曲结束后播放。"
            } else {
                status = "播放服务尚未准备好，未能排入本地下一首。"
            }
        }
    }

    val searchSourceKeyword: () -> Unit = {
        focusManager.clearFocus()
        val keyword = manualSearchQuery.trim()
        if (keyword.isBlank()) {
            status = "请输入要搜索的歌名或歌手。"
        } else if (busy) {
            status = "当前任务还没完成，请稍候。"
        } else {
            selectedTrack = null
            batchSelectionMode = null
            selectedSourceKeys = emptySet()
            manualSourceSearchActive = true
            musicSearchViewModel.clearResults()
            status = "正在搜索音源《" + keyword + "》……"
            scope.launch {
                try {
                    val cookie = readFlacSiteCookieHeader()
                    val results = musicSearchViewModel.search(
                        MusicSearchRequest(
                            keyword = keyword,
                            platform = flacPlatform,
                            backend = sourceProvider,
                            cookie = cookie,
                            userAgent = fallbackUserAgent,
                        ),
                    ).await()
                    status = if (results.isEmpty()) {
                        "没有找到匹配音源。可以切换音源平台或检查关键词后重试。"
                    } else {
                        "找到 " + results.size + " 个候选版本，请核对歌手和专辑后下载。"
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    val detail = error.message?.takeIf { it.isNotBlank() } ?: "音源服务暂不可用"
                    status = "搜索失败：" + detail
                    captureError("直接搜索音源", error)
                    if (shouldOpenFlacSessionPage(detail, sourceProvider)) {
                        openDownloadSiteSessionPage()
                    }
                }
            }
        }
    }

    val downloadAndSave: (
        String, String, String?, String?, String, String?, MusicTrack?, FlacSiteSong?
    ) -> Unit = { url, userAgent, disposition, mimeType, referer, cookie, track, sourceSong ->
        val uri = runCatching { Uri.parse(url) }.getOrNull()
        if (uri == null || uri.scheme?.lowercase() !in setOf("http", "https") || uri.host.isNullOrBlank()) {
            status = "这不是有效的音频下载地址，请重新获取音源。"
        } else if (isSyncing || isSearchingFlac || isResolvingUrl || isDownloading) {
            status = "已有任务正在运行，请稍候。"
        } else {
            verificationOpen = false
            activeDownloadDestinationName = destinationFolderName
            downloadViewModel.start(
                DownloadWorkflowRequest(
                    url = url,
                    userAgent = userAgent,
                    disposition = disposition,
                    mimeTypeHint = mimeType,
                    referer = referer,
                    cookie = cookie,
                    fallbackUserAgent = fallbackUserAgent,
                    track = track,
                    sourceSong = sourceSong,
                    namingFormat = namingFormat,
                    selectedQuality = selectedQuality,
                    writeAudioTags = writeAudioTags,
                    downloadLyrics = downloadLyrics,
                    saveWordByWordLyrics = saveWordByWordLyrics,
                    saveTranslatedLyrics = saveTranslatedLyrics,
                    saveRomanizationLyrics = saveRomanizationLyrics,
                    folderRule = folderRule,
                    playlist = playlist,
                    destinationTreeUri = destinationTreeUri,
                ),
            )
        }
    }
    val latestDownloadAndSave by rememberUpdatedState(downloadAndSave)

    val onWebsiteDownload: (
        String, String, String?, String?, String, String?
    ) -> Unit = { url, userAgent, disposition, mimeType, referer, cookie ->
        latestDownloadAndSave(
            url,
            userAgent,
            disposition,
            mimeType,
            referer,
            cookie,
            selectedTrack,
            null,
        )
    }
    val latestWebsiteDownload by rememberUpdatedState(onWebsiteDownload)

    val resolveSourceCoverUrl: suspend (FlacSiteSong) -> String = { song ->
        playbackCoverRepository.resolveCoverUrl(song)
    }
    val sourceSongKey: (FlacSiteSong) -> String = { song -> song.platform + ":" + song.id }
    val stopPreview: () -> Unit = {
        previewPlaybackGeneration += 1L
        previewUrlRetryAttemptedSongKey = null
        previewResolveJob?.cancel()
        previewResolveJob = null
        pendingPreviewRequestMediaId = null
        if (adjacentPreviewSearchJob?.isActive == true) musicSearchViewModel.clearResults()
        adjacentPreviewSearchJob?.cancel()
        adjacentPreviewSearchJob = null
        playerConnection.stop()
        previewSong = null
        previewCurrentTrack = null
        previewCurrentPlaylistId = null
        previewQueue = emptyList()
        queuedNextPreview = null
        queuedNextTrack = null
        queuedNextPlaylistId = null
        queuedNextMode = null
        previewCoverUrl = ""
        previewLyrics = ""
        previewTranslatedLyrics = ""
        isPreviewLoading = false
        isPreviewPlaying = false
        isPreviewLyricsLoading = false
        showPreviewDetails = floatingLyricsExpandedByDefault
        showTranslatedPreviewLyric = floatingLyricsTranslatedByDefault
        previewPositionState.value = 0
        previewDurationMs = 0
    }
    val playPreview: (FlacSiteSong) -> Unit = { song ->
        val songKey = sourceSongKey(song)
        if (previewUrlRetryAttemptedSongKey != songKey) {
            previewUrlRetryAttemptedSongKey = null
            // A newly initiated play gets a fresh one-shot retry budget. A retry of the
            // currently failing stream keeps its budget because the key is still marked.
            previewResolveRetryAttemptedSongKey = null
        }
        val historyRestore = pendingHistoryRestore?.takeIf { it.mediaId == songKey }
        val currentPlaylistTrack = previewCurrentTrack?.takeIf {
            previewSong?.let(sourceSongKey) == songKey && previewCurrentPlaylistId != null
        }
        val recentPlaylistTrack = historyRestore?.playlistTrack ?: currentPlaylistTrack ?: selectedTrack
        val visiblePlaylistId = when (inputMode) {
            "liked" -> likedPlaylist?.id
            "playlist" -> publicPlaylist?.id ?: playlist?.id
            else -> playlist?.id
        }
        // A source-search result is only the audio version of a playlist track. Preserve the
        // playlist identity already attached to that track instead of deriving it from the
        // currently displayed playlist, which may have changed while playback continued.
        val recentPlaylistId = resolvePreviewPlaylistId(
            requestedTrackId = recentPlaylistTrack?.id,
            historyTrackId = historyRestore?.playlistTrack?.id,
            historyPlaylistId = historyRestore?.playlistId,
            currentTrackId = previewCurrentTrack?.id,
            currentPlaylistId = previewCurrentPlaylistId,
            selectedTrackId = selectedTrack?.id,
            visiblePlaylistId = visiblePlaylistId,
        )
        val recentPlaylist = when (recentPlaylistId) {
            likedPlaylist?.id -> likedPlaylist
            publicPlaylist?.id -> publicPlaylist
            else -> playlist?.takeIf { it.id == recentPlaylistId && recentPlaylistTrack != null }
        }
        val recentPlaylistMode = historyRestore?.playlistMode ?: previewPlaylistModeForTrack(
            currentPlaylistId = recentPlaylistId,
            likedPlaylistId = likedPlaylist?.id,
            publicPlaylistId = publicPlaylist?.id,
            fallbackMode = inputMode,
        )
        val recentPlaylistPosition = if (recentPlaylist != null && recentPlaylistTrack != null) {
            findPlaylistTrackPosition(recentPlaylistTrack.id, recentPlaylist, pageCache, recentPlaylistMode)
        } else null
        val artworkSong = if (song.platform == "local") song else {
            preferPlaylistTrackCover(song, recentPlaylistTrack?.coverUrl)
        }
        val activePlaybackState = playerConnection.snapshot.value.playbackState
        if (
            previewSong?.let(sourceSongKey) == songKey &&
            playerConnection.isCurrent(songKey) &&
            activePlaybackState != androidx.media3.common.Player.STATE_IDLE &&
            activePlaybackState != androidx.media3.common.Player.STATE_ENDED
        ) {
            runCatching {
                playerConnection.togglePlayPause()
                status = if (isPreviewPlaying) "播放已暂停。" else "正在播放《" + song.title + "》。"
            }.onFailure { error ->
                status = "试听控制失败：" + (error.message ?: "请重试")
            }
        } else if (!isPreviewLoading || previewSong?.let(sourceSongKey) != songKey) {
            previewResolveJob?.cancel()
            previewResolveJob = null
            queuedNextPreview = null
            queuedNextTrack = null
            queuedNextPlaylistId = null
            queuedNextMode = null
            previewPlaybackGeneration += 1L
            val playbackGeneration = previewPlaybackGeneration
            pendingPreviewRequestMediaId = songKey
            playerConnection.stop()
            previewSong = song
            previewCurrentTrack = recentPlaylistTrack
            previewCurrentPlaylistId = recentPlaylist?.id ?: recentPlaylistId
            previewQueue = when {
                flacResults.any { sourceSongKey(it) == songKey } -> flacResults.toList()
                previewQueue.any { sourceSongKey(it) == songKey } -> previewQueue
                else -> listOf(song)
            }
            previewCoverUrl = artworkSong.coverUrl
            previewLyrics = ""
            previewTranslatedLyrics = ""
            showTranslatedPreviewLyric = floatingLyricsTranslatedByDefault
            previewPositionState.value = 0
            previewDurationMs = 0
            isPreviewPlaying = false
            isPreviewLoading = true
            isPreviewLyricsLoading = true
            status = if (song.platform == "local") "正在准备播放本地歌曲《" + song.title + "》……" else "正在准备播放《" + song.title + "》的试听……"
            val playbackTraceStartedAt = RecentOperationTrace.start()
            var traceService = if (song.platform == "local") "本地文件" else if (song.platform.startsWith("gd:")) "GD Studio" else "hi.cn"
            val tracePlatform = if (song.platform == "local") "local" else song.platform.removePrefix("gd:").ifBlank { flacPlatform }
            val traceSourceType = if (song.platform == "local") "本地文件" else "在线试听流"
            previewResolveJob = playbackScope.launch {
                try {
                    val cookie = if (song.platform == "local") null else readFlacSiteCookieHeader()
                    val (audioUrl, usedGdStudio) = if (song.platform == "local") {
                        val normalizedLocalUri = normalizePlaybackUri(song.id) ?: throw IOException("本地歌曲地址无效，请重新扫描本地音乐。")
                        withContext(Dispatchers.IO) { LocalMusicScanner.verifyPlayableUri(context, Uri.parse(normalizedLocalUri)) }
                        normalizedLocalUri to false
                    } else {
                        var resolved: Pair<String, Boolean>? = null
                        var retryAttempt = 0
                        while (resolved == null) {
                            try {
                                resolved = withContext(Dispatchers.IO) {
                                    downloadUrlRepository.resolveDownloadUrl(
                                        song = song,
                                        format = PREVIEW_AUDIO_FORMAT,
                                        bitrate = PREVIEW_AUDIO_BITRATE,
                                        cookie = cookie,
                                        userAgent = fallbackUserAgent,
                                    )
                                }
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: Exception) {
                                val ioFailure = generateSequence(error as Throwable?) { it.cause }
                                    .filterIsInstance<IOException>()
                                    .firstOrNull()
                                if (retryAttempt >= 1 || ioFailure == null ||
                                    !GdStudioApiClient.isTransientPreviewResolutionFailure(ioFailure)
                                ) throw error
                                retryAttempt++
                                previewResolveRetryAttemptedSongKey = songKey
                                downloadUrlRepository.invalidateDownloadUrl(
                                    song,
                                    PREVIEW_AUDIO_FORMAT,
                                    PREVIEW_AUDIO_BITRATE,
                                )
                                status = "试听地址暂时不可用，650ms 后在当前音源重试一次……"
                                delay(650)
                            }
                        }
                        resolved ?: throw IOException("当前音源未能返回可用试听地址。")
                    }
                    if (playbackGeneration != previewPlaybackGeneration ||
                        previewSong?.let(sourceSongKey) != songKey
                    ) return@launch
                    if (song.platform != "local") {
                        traceService = if (usedGdStudio) "GD Studio" else "hi.cn"
                    }

                    // The URL may have been resolved by the alternate provider; use the
                    // provider that actually returned the URL, not the original search row.
                    val referer = if (usedGdStudio) {
                        "https://music.gdstudio.xyz/"
                    } else {
                        FLAC_SITE_HOME
                    }
                    val headers = mutableMapOf(
                        "User-Agent" to fallbackUserAgent,
                        "Referer" to referer,
                    )
                    if (!cookie.isNullOrBlank() && !usedGdStudio) {
                        headers["Cookie"] = cookie
                    }

                    val requestHeaders = if (song.platform == "local") emptyMap() else headers
                    val playbackItem = Media3PlaybackItem(
                        mediaId = songKey,
                        uri = audioUrl,
                        sourceKey = songKey,
                        title = song.title,
                        artist = song.artist,
                        album = song.album,
                        coverUrl = artworkSong.coverUrl,
                        durationMs = song.durationMs.coerceAtLeast(0L),
                        platform = song.platform,
                        requestHeaders = requestHeaders,
                        playlistMode = recentPlaylistMode.takeIf { recentPlaylist != null && recentPlaylistTrack != null },
                        playlistId = recentPlaylist?.id ?: recentPlaylistId,
                        trackId = recentPlaylistTrack?.id,
                        retryCount = if (
                            previewUrlRetryAttemptedSongKey == songKey ||
                            previewResolveRetryAttemptedSongKey == songKey
                        ) MAX_AUTOMATIC_PREVIEW_URL_RETRIES else 0,
                    )
                    if (playbackGeneration != previewPlaybackGeneration ||
                        previewSong?.let(sourceSongKey) != songKey
                    ) return@launch
                    val localQueuePlan = if (song.platform == "local") {
                        localPlaybackQueuePlan(previewQueue, songKey)
                    } else null
                    val queueItems = localQueuePlan?.items ?: listOf(playbackItem)
                    val startIndex = localQueuePlan?.startIndex ?: 0
                    playerConnection.playQueueAndAwait(queueItems, startIndex)
                    if (pendingPreviewRequestMediaId == songKey &&
                        playerConnection.snapshot.value.mediaId == songKey
                    ) {
                        pendingPreviewRequestMediaId = null
                    }
                    if (song.platform == "local") {
                        playbackScope.launch {
                            delay(LOCAL_PREVIEW_LOAD_TIMEOUT_MS)
                            if (playbackGeneration == previewPlaybackGeneration &&
                                previewSong?.let { it.platform + ":" + it.id } == songKey &&
                                isPreviewLoading
                            ) {
                                isPreviewLoading = false
                                isPreviewLyricsLoading = false
                                val latestSnapshot = playerConnection.snapshot.value
                                val playbackStateLabel = when (latestSnapshot.playbackState) {
                                    androidx.media3.common.Player.STATE_IDLE -> "IDLE"
                                    androidx.media3.common.Player.STATE_BUFFERING -> "BUFFERING"
                                    androidx.media3.common.Player.STATE_READY -> "READY"
                                    androidx.media3.common.Player.STATE_ENDED -> "ENDED"
                                    else -> "UNKNOWN(" + latestSnapshot.playbackState + ")"
                                }
                                val diagnostic = "播放器=$playbackStateLabel，媒体匹配=" + (latestSnapshot.mediaId == songKey) +
                                    "，加载中=" + latestSnapshot.isLoading + "，正在播放=" + latestSnapshot.isPlaying +
                                    "，媒体 ID=" + (latestSnapshot.mediaId ?: "无")
                                val message = latestSnapshot.playbackError?.takeIf(String::isNotBlank)
                                    ?: latestSnapshot.connectionError?.takeIf(String::isNotBlank)
                                    ?: "本地文件读取预检已通过，但播放器在 15 秒内没有进入可播放状态（$diagnostic）。"
                                RecentOperationTrace.record(playbackTraceStartedAt, "本地文件", "local", "播放", "Media3", "加载超时", diagnostic)
                                status = "本地音乐加载失败：《${song.title}》：$message"
                                captureError("本地音乐播放加载超时", IOException(message))
                            }
                        }
                    }
                    pendingPreviewTrace = PendingPreviewTrace(
                        mediaId = songKey,
                        startedAtNanos = playbackTraceStartedAt,
                        service = traceService,
                        platform = tracePlatform,
                        sourceType = traceSourceType,
                    )
                    if (historyRestore != null) pendingHistoryRestore = null

                    if (song.platform != "local") playbackScope.launch {
                        val cover = withContext(Dispatchers.IO) { resolveSourceCoverUrl(artworkSong) }
                        if (playbackGeneration == previewPlaybackGeneration &&
                            previewSong?.let(sourceSongKey) == songKey && cover.isNotBlank()
                        ) {
                            previewCoverUrl = cover
                            playerConnection.updateCurrentArtwork(songKey, cover)
                        }
                    }
                    playbackScope.launch {
                        val lyrics = withContext(Dispatchers.IO) {
                            val nativeNetEaseId = if (song.platform == "wyy" || song.platform == "netease") {
                                song.id.toLongOrNull()?.takeIf { it > 0L } ?: 0L
                            } else 0L
                            if (song.platform == "local") {
                                runCatching {
                                    LocalMusicScanner.readEmbeddedLyricsPair(context, Uri.parse(song.id))
                                }.getOrDefault(PreviewLyrics())
                            } else {
                                playbackLyricsRepository.resolveStreamLyrics(
                                    song = song,
                                    nativeNetEaseId = nativeNetEaseId,
                                    cookie = cookie,
                                    userAgent = fallbackUserAgent,
                                )
                            }
                        }
                        if (playbackGeneration == previewPlaybackGeneration &&
                            previewSong?.let(sourceSongKey) == songKey
                        ) {
                            previewLyrics = lyrics.original.trim()
                            previewTranslatedLyrics = lyrics.translated.trim()
                            showTranslatedPreviewLyric = floatingLyricsTranslatedByDefault
                            isPreviewLyricsLoading = false
                        }
                    }
                } catch (error: CancellationException) {
                    if (playbackGeneration == previewPlaybackGeneration &&
                        previewSong?.let(sourceSongKey) == songKey
                    ) {
                        if (pendingPreviewRequestMediaId == songKey) pendingPreviewRequestMediaId = null
                        isPreviewLoading = false
                        isPreviewLyricsLoading = false
                    }
                    throw error
                } catch (error: Exception) {
                    if (playbackGeneration == previewPlaybackGeneration &&
                        previewSong?.let(sourceSongKey) == songKey
                    ) {
                        if (pendingPreviewRequestMediaId == songKey) pendingPreviewRequestMediaId = null
                        isPreviewLoading = false
                        isPreviewLyricsLoading = false
                        if (pendingPreviewTrace?.mediaId == songKey) pendingPreviewTrace = null
                        if (pendingHistoryRestore?.mediaId == songKey) pendingHistoryRestore = null
                        if (skipHistoryPushForMediaId == songKey) skipHistoryPushForMediaId = null
                        RecentOperationTrace.record(
                            playbackTraceStartedAt, traceService, tracePlatform,
                            "试听", "Media3", "播放失败", traceSourceType,
                        )
                        val chainMessage = generateSequence(error as Throwable?) { it.cause }
                            .mapNotNull { it.message }
                            .joinToString(" ")
                        val candidateUnavailable =
                            chainMessage.contains("下载站无法解析该候选歌曲的下载地址") ||
                                chainMessage.contains("Song not found", ignoreCase = true) ||
                                chainMessage.contains("下载站没有返回有效的下载地址") ||
                                chainMessage.contains("GD Studio API 请求失败：HTTP 503")
                        val queue = previewQueue
                        val currentIndex = queue.indexOfFirst { sourceSongKey(it) == songKey }
                        val nextCandidate = if (currentIndex >= 0) {
                            queue.drop(currentIndex + 1).firstOrNull()
                        } else null
                        if (candidateUnavailable && nextCandidate != null) {
                            status = "当前候选音源暂不可用，正在自动尝试下一个版本：《${nextCandidate.title}》。"
                            playPreviewRef.value(nextCandidate)
                        } else {
                            status = "试听失败：" + (error.message?.takeIf { it.isNotBlank() } ?: "音源暂不可用")
                            captureError("解析试听音源", error)
                        }
                    }
                }
            }
        }
    }

    SideEffect {
        playPreviewRef.value = playPreview
    }

    DisposableEffect(appState) {
        onDispose { appState.floatingMiniPlayerCommandHandler.value = null }
    }

    SideEffect {
        appState.floatingMiniPlayerCommandHandler.value = { command, seekPosition ->
            when (command) {
                FloatingMiniPlayerService.COMMAND_CLOSE_OVERLAY -> {
                    floatingOverlayDismissedForSession = true
                    FloatingMiniPlayerService.stop(context)
                }
                // Keep the v1.29 session-scoped close behavior separate from the
                // system media card's global on/off switch.
                FloatingMiniPlayerService.COMMAND_TOGGLE_OVERLAY -> {
                    if (floatingOverlayEnabled) {
                        floatingOverlayEnabled = false
                        folderPreferences.edit().putBoolean("floating_overlay_enabled", false).apply()
                        FloatingMiniPlayerService.stop(context)
                        status = "已关闭悬浮窗，试听继续播放。"
                    } else if (Settings.canDrawOverlays(context)) {
                        floatingOverlayEnabled = true
                        folderPreferences.edit().putBoolean("floating_overlay_enabled", true).apply()
                        status = "已开启悬浮窗。"
                    } else {
                        status = "需要先授予显示在其他应用上层的权限。"
                        overlayPermissionLauncher.launch(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
                        )
                    }
                }
                FloatingMiniPlayerService.COMMAND_TOGGLE_PLAY -> previewSong?.let { playPreview(it) }
                FloatingMiniPlayerService.COMMAND_MEDIA_PLAY -> {
                    val currentSong = previewSong
                    val currentState = playerConnection.snapshot.value.playbackState
                    when {
                        isPreviewLoading -> Unit
                        currentSong != null &&
                            playerConnection.isCurrent(currentSong.platform + ":" + currentSong.id) &&
                            currentState != androidx.media3.common.Player.STATE_IDLE &&
                            currentState != androidx.media3.common.Player.STATE_ENDED -> {
                            playerConnection.play()
                            status = "正在播放《" + currentSong.title + "》。"
                        }
                        currentSong != null -> playPreviewRef.value(currentSong)
                    }
                }
                FloatingMiniPlayerService.COMMAND_MEDIA_PAUSE -> {
                    runCatching {
                        playerConnection.pause()
                        status = "播放已暂停。"
                    }.onFailure { status = "暂停播放失败：" + (it.message ?: "请重试") }
                }
                FloatingMiniPlayerService.COMMAND_PREVIOUS -> {
                    if (!playerConnection.playQueuedPrevious()) {
                        previewNavigationHandler?.invoke(-1, false)
                    }
                }
                FloatingMiniPlayerService.COMMAND_NEXT -> {
                    if (!playerConnection.playQueuedNext()) {
                        previewNavigationHandler?.invoke(1, false)
                    }
                }
                FloatingMiniPlayerService.COMMAND_TOGGLE_DETAILS -> showPreviewDetails = !showPreviewDetails
                FloatingMiniPlayerService.COMMAND_TOGGLE_TRANSLATION -> showTranslatedPreviewLyric = !showTranslatedPreviewLyric
                FloatingMiniPlayerService.COMMAND_TOGGLE_PLAYBACK_MODE -> cyclePlaybackMode()
                FloatingMiniPlayerService.COMMAND_SEEK -> {
                    val target = seekPosition.coerceAtLeast(0)
                    previewPositionState.value = target
                    runCatching { playerConnection.seekTo(target) }
                }
                FloatingMiniPlayerService.COMMAND_CLOSE -> {
                    // Stop playback without changing the user's overlay preference.
                    stopPreview()
                    FloatingMiniPlayerService.stop(context)
                }
                FloatingMiniPlayerService.COMMAND_CLOSE_APP -> {
                    // A five-second hold is an explicit full exit: release the Media3
                    // playback session, remove the overlay, and remove the task.
                    floatingOverlayDismissedForSession = true
                    fallbackMiniPlayerDismissedForSession = true
                    stopPreview()
                    FloatingMiniPlayerService.stop(context)
                    (context as? MainActivity)?.finishAndRemoveTask()
                }
            }
        }
    }

    val playAdjacentPreview: (Int) -> Unit = { direction ->
        val handledByServiceQueue = when {
            direction > 0 -> playerConnection.playQueuedNext()
            direction < 0 -> playerConnection.playQueuedPrevious()
            else -> false
        }
        if (handledByServiceQueue) {
            status = if (direction > 0) "正在播放已排队的下一首。" else "正在返回上一首。"
        } else {
            previewNavigationHandler?.invoke(direction, false)
        }
    }

    val downloadManualSearchResult: (FlacSiteSong) -> Unit = { song ->
        if (isResolvingUrl || isDownloading) {
            status = "当前下载任务还没完成，请稍候。"
        } else {
            val cookie = readFlacSiteCookieHeader()
            activeDownloadDestinationName = destinationFolderName
            downloadViewModel.startFromSource(
                DownloadSourceRequest(
                    song = song,
                    cookie = cookie,
                    userAgent = fallbackUserAgent,
                    track = selectedTrack ?: metadataTrackForSource(song),
                    namingFormat = namingFormat,
                    selectedQuality = selectedQuality,
                    writeAudioTags = writeAudioTags,
                    downloadLyrics = downloadLyrics,
                    saveWordByWordLyrics = saveWordByWordLyrics,
                    saveTranslatedLyrics = saveTranslatedLyrics,
                    saveRomanizationLyrics = saveRomanizationLyrics,
                    folderRule = folderRule,
                    playlist = playlist,
                    destinationTreeUri = destinationTreeUri,
                ),
            )
        }
    }

    val pageCacheKey: (String, String, Int, Int) -> String = { mode, id, size, page ->
        playlistBatchCacheKey(mode, id, size, page)
    }

    val knownTracks = remember(playlist, pageCache, inputMode) {
        continuousPlaylistTracks(inputMode, playlist, pageCache)
    }
    val normalizedPlaylistFilter = remember(filterText) { filterText.trim() }
    val filteredKnownTracks = remember(knownTracks, normalizedPlaylistFilter) {
        knownTracks.filter {
            normalizedPlaylistFilter.isBlank() ||
                it.title.contains(normalizedPlaylistFilter, ignoreCase = true) ||
                it.artists.contains(normalizedPlaylistFilter, ignoreCase = true) ||
                it.album.contains(normalizedPlaylistFilter, ignoreCase = true)
        }
    }
    val playlistTabKnownTracks = remember(playlistTabPlaylist, pageCache, playlistTabInputMode) {
        continuousPlaylistTracks(playlistTabInputMode, playlistTabPlaylist, pageCache)
    }
    val normalizedPlaylistTabFilter = remember(playlistTabFilterText) { playlistTabFilterText.trim() }
    val filteredPlaylistTabTracks = remember(playlistTabKnownTracks, normalizedPlaylistTabFilter) {
        playlistTabKnownTracks.filter {
            normalizedPlaylistTabFilter.isBlank() ||
                it.title.contains(normalizedPlaylistTabFilter, ignoreCase = true) ||
                it.artists.contains(normalizedPlaylistTabFilter, ignoreCase = true) ||
                it.album.contains(normalizedPlaylistTabFilter, ignoreCase = true)
        }
    }
    // Playback can outlive a tab switch. Keep previous/next bound to the playlist that started playback.
    val previewPlaylistModeForNavigation = previewPlaylistModeForTrack(
        currentPlaylistId = previewCurrentPlaylistId,
        likedPlaylistId = likedPlaylist?.id,
        publicPlaylistId = publicPlaylist?.id,
        fallbackMode = inputMode,
    )
    val previewPlaylistForNavigation = when (previewPlaylistModeForNavigation) {
        "liked" -> likedPlaylist
        "playlist" -> publicPlaylist
        else -> null
    }
    val previewFilterTextForNavigation = if (previewPlaylistModeForNavigation == "liked") likedFilterText else publicFilterText
    val previewKnownTracksForNavigation = previewPlaylistForNavigation?.let { active ->
        val prefix = "$previewPlaylistModeForNavigation:${active.id}:"
        val cached = pageCache.entries
            .filter { it.key.startsWith(prefix) }
            .sortedBy { entry ->
                val parts = entry.key.split(":")
                val size = parts.getOrNull(2)?.toIntOrNull() ?: 100
                val page = parts.getOrNull(3)?.toIntOrNull() ?: 1
                (page - 1) * size
            }
            .flatMap { it.value }
        (active.tracks + cached).distinctBy { it.id }
    }.orEmpty()
    val previewFilteredTracksForNavigation = previewKnownTracksForNavigation.filter {
        previewFilterTextForNavigation.isBlank() ||
            it.title.contains(previewFilterTextForNavigation.trim(), ignoreCase = true) ||
            it.artists.contains(previewFilterTextForNavigation.trim(), ignoreCase = true) ||
            it.album.contains(previewFilterTextForNavigation.trim(), ignoreCase = true)
    }
    val navigatePlaylistPreview: (Int, Boolean) -> Unit = remember(
        previewKnownTracksForNavigation,
        previewFilteredTracksForNavigation,
        previewPlaylistForNavigation?.id,
        previewPlaylistModeForNavigation,
        previewFilterTextForNavigation,
        pageSize,
        pageCache,
        playbackMode,
        recentlyPlayedKeys,
        recentPlaylistPositions,
        previewCurrentTrack?.id,
        previewCurrentPlaylistId,
        isSearchingFlac,
        isResolvingUrl,
        isDownloading,
        isPreviewLoading,
    ) {
        { direction, automaticAdvance ->
            if (isResolvingUrl || isDownloading ||
                (isSearchingFlac && adjacentPreviewSearchJob?.isActive != true)
            ) {
                status = "正在准备当前试听，请稍候。"
            } else {
                val currentTrack = previewCurrentTrack
                val currentPlaylist = previewPlaylistForNavigation
                val activePlaylistId = previewCurrentPlaylistId
                if (currentTrack == null || currentPlaylist == null || activePlaylistId != currentPlaylist.id) {
                    status = "当前播放歌曲不在已加载的原歌单中，无法定位相邻曲目；不会切换到直接搜歌队列。"
                } else {
                    val modeAtRequest = previewPlaylistModeForNavigation
                    val filterAtRequest = previewFilterTextForNavigation
                    val playlistIdAtRequest = currentPlaylist.id
                    val expectedTrackId = currentTrack.id
                    val currentIndex: Int? = if (filterAtRequest.isNotBlank()) {
                        previewFilteredTracksForNavigation.indexOfFirst { it.id == expectedTrackId }.takeIf { it >= 0 }
                    } else {
                        val fromBase = currentPlaylist.tracks.indexOfFirst { it.id == expectedTrackId }
                        val locatedIndex = if (fromBase >= 0) {
                            fromBase
                        } else {
                            pageCache.entries.asSequence()
                                .filter { it.key.startsWith("$modeAtRequest:$playlistIdAtRequest:") }
                                .mapNotNull { entry ->
                                    val parts = entry.key.split(":")
                                    val cacheSize = parts.getOrNull(2)?.toIntOrNull() ?: return@mapNotNull null
                                    val cachePage = parts.getOrNull(3)?.toIntOrNull() ?: return@mapNotNull null
                                    val localIndex = entry.value.indexOfFirst { it.id == expectedTrackId }
                                    if (localIndex < 0) null else (cachePage - 1) * cacheSize + localIndex
                                }
                                .minOrNull() ?: -1
                        }
                        locatedIndex.takeIf { it >= 0 }
                    }
                    val navigationQueueSize = if (filterAtRequest.isNotBlank()) {
                        previewFilteredTracksForNavigation.size
                    } else currentPlaylist.totalTrackCount
                    val targetPosition: Int? = when {
                        currentIndex == null -> null
                        playbackMode == 1 && direction > 0 && navigationQueueSize > 1 -> run {
                            val playlistRecentPrefix = "playlist:$modeAtRequest:$playlistIdAtRequest:"
                            val recentPlaylistKeys = recentlyPlayedKeys
                                .filter { it.startsWith(playlistRecentPrefix) }
                                .toSet()
                            val recentPositions = if (filterAtRequest.isBlank()) {
                                recentPlaylistPositions["$modeAtRequest:$playlistIdAtRequest"].orEmpty().toSet()
                            } else emptySet()
                            shuffleCandidatePositions(
                                totalCount = navigationQueueSize,
                                currentIndex = currentIndex ?: -1,
                                recentPositions = recentPositions,
                                recentTrackKeys = recentPlaylistKeys,
                                trackKeyAt = { position ->
                                    val candidate = if (filterAtRequest.isNotBlank()) {
                                        previewFilteredTracksForNavigation.getOrNull(position)
                                    } else {
                                        playlistTrackAtPosition(position, currentPlaylist, pageCache, modeAtRequest)
                                    }
                                    candidate?.let {
                                        MusicMetaPersistence.playlistTrackKey(modeAtRequest, playlistIdAtRequest, it.id)
                                    }
                                },
                            ).randomOrNull()
                        }
                        else -> currentIndex + direction
                    }
                    if (targetPosition == null) {
                        status = "当前曲目不在已加载的歌单列表中，无法定位上一首 / 下一首。"
                    } else if (filterAtRequest.isBlank() && targetPosition !in 0 until currentPlaylist.totalTrackCount) {
                        status = if (direction < 0) "已经是歌单第一首。" else "已经是歌单最后一首。"
                    } else if (filterAtRequest.isNotBlank() && targetPosition !in previewFilteredTracksForNavigation.indices) {
                        status = if (direction < 0) "已经是当前筛选结果的第一首。" else "已经是当前筛选结果的最后一首。"
                    } else {
                        val cachePrefix = "$modeAtRequest:$playlistIdAtRequest:"
                        val targetFromLoaded = if (filterAtRequest.isNotBlank()) {
                            previewFilteredTracksForNavigation.getOrNull(targetPosition)
                        } else {
                            currentPlaylist.tracks.getOrNull(targetPosition) ?:
                                pageCache.entries.asSequence()
                                    .filter { it.key.startsWith(cachePrefix) }
                                    .sortedBy { entry ->
                                        val parts = entry.key.split(":")
                                        if (parts.getOrNull(2)?.toIntOrNull() == pageSize) 0 else 1
                                    }
                                    .mapNotNull { entry ->
                                        val parts = entry.key.split(":")
                                        val cacheSize = parts.getOrNull(2)?.toIntOrNull() ?: return@mapNotNull null
                                        val cachePage = parts.getOrNull(3)?.toIntOrNull() ?: return@mapNotNull null
                                        val batchStart = (cachePage - 1) * cacheSize
                                        val localTarget = targetPosition - batchStart
                                        entry.value.getOrNull(localTarget)
                                    }
                                    .firstOrNull()
                        }
                        val searchAndPlay = { targetTrack: MusicTrack ->
                            previewResolveJob?.cancel()
                            previewResolveJob = null
                            adjacentPreviewSearchJob?.cancel()
                            musicSearchViewModel.clearResults()
                            status = "正在为《${targetTrack.title}》查找匹配音源……"
                            adjacentPreviewSearchJob = playbackScope.launch {
                                delay(250)
                                try {
                                    val cookie = readFlacSiteCookieHeader()
                                    val matches = musicSearchViewModel.search(
                                        MusicSearchRequest(
                                            keyword = listOf(targetTrack.title, targetTrack.artists)
                                                .filter { it.isNotBlank() }.joinToString(" "),
                                            platform = flacPlatform,
                                            backend = sourceProvider,
                                            cookie = cookie,
                                            userAgent = fallbackUserAgent,
                                            fallbackKeyword = targetTrack.title,
                                            allowSecondaryKeyword = !automaticAdvance,
                                        ),
                                    ).await()
                                    if (previewCurrentTrack?.id != expectedTrackId ||
                                        previewCurrentPlaylistId != playlistIdAtRequest
                                    ) {
                                        return@launch
                                    }
                                    val match = bestFlacTrackMatch(targetTrack, matches)
                                    if (match == null) {
                                        if (matches.isNotEmpty()) {
                                            selectedTrack = targetTrack
                                            manualSourceSearchActive = false
                                        }
                                        status = when {
                                            matches.isEmpty() -> "《${targetTrack.title}》没有找到可用音源，保留当前试听。"
                                            else -> "找到多个《${targetTrack.title}》候选版本，但无法可靠确认唯一匹配项，保留当前试听。请在下方候选列表中手动选择。"
                                        }
                                    } else {
                                        selectedTrack = targetTrack
                                        previewCurrentTrack = targetTrack
                                        previewCurrentPlaylistId = playlistIdAtRequest
                                        manualSourceSearchActive = false
                                        status = "正在播放《${targetTrack.title}》的匹配版本（${match.basis.label}）。"
                                        playPreview(match.song)
                                        // Restore the playlist context after playPreview updates UI state.
                                        previewCurrentTrack = targetTrack
                                        previewCurrentPlaylistId = playlistIdAtRequest
                                    }
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Exception) {
                                    if (previewCurrentTrack?.id == expectedTrackId &&
                                        previewCurrentPlaylistId == playlistIdAtRequest &&
                                        inputMode == modeAtRequest
                                    ) {
                                        if (isGdStudioNoCandidatesError(error)) {
                                            status = "GD Studio 暂无《${targetTrack.title}》的可用候选，当前试听保持不变。可稍后重试或切换音乐平台 / API 服务。"
                                        } else {
                                            status = "查找上一首 / 下一首音源失败：" + (error.message?.takeIf { it.isNotBlank() } ?: "请重试")
                                            captureError("上一首 / 下一首试听", error)
                                        }
                                    }
                                }
                            }
                        }
                        if (targetFromLoaded != null) {
                            searchAndPlay(targetFromLoaded)
                        } else if (filterAtRequest.isNotBlank()) {
                            status = "目标曲目尚未加载，请先翻到对应页。"
                        } else {
                            previewResolveJob?.cancel()
                            previewResolveJob = null
                            status = "正在读取歌单中的下一首曲目……"
                            playbackScope.launch {
                                try {
                                    val batchOffset = (targetPosition / 100) * 100
                                    val batchLimit = minOf(100, currentPlaylist.totalTrackCount - batchOffset)
                                    val loadedPage = playlistViewModel.loadBatch(
                                        mode = modeAtRequest,
                                        playlistId = playlistIdAtRequest,
                                        offset = batchOffset,
                                        limit = batchLimit.coerceAtLeast(1),
                                        cacheResult = false,
                                    ).await()
                                    if (previewCurrentTrack?.id != expectedTrackId ||
                                        previewCurrentPlaylistId != playlistIdAtRequest
                                    ) {
                                        return@launch
                                    }
                                    playlistViewModel.storePageBatch(
                                        mode = modeAtRequest,
                                        playlistId = playlistIdAtRequest,
                                        offset = batchOffset,
                                        tracks = loadedPage.tracks,
                                    )
                                    val targetTrack = loadedPage.tracks.getOrNull(targetPosition - batchOffset)
                                    if (targetTrack != null) {
                                        searchAndPlay(targetTrack)
                                    } else {
                                        status = "歌单未返回目标曲目，无法自动切换。"
                                    }
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Exception) {
                                    status = "读取下一首曲目失败：" + (error.message?.takeIf { it.isNotBlank() } ?: "请重试")
                                    captureError("读取相邻歌单曲目", error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val navigatePreviewAction: (Int, Boolean) -> Unit = { direction, automaticAdvance ->
        val activeSong = previewSong
        if (direction < 0 && playbackMode == 1) {
            val previousEntry = previewPlaybackHistory.lastOrNull()
            if (previousEntry == null) {
                status = "随机播放历史中没有可返回的上一首。"
            } else {
                previewPlaybackHistory = previewPlaybackHistory.dropLast(1)
                pendingHistoryRestore = previousEntry
                skipHistoryPushForMediaId = previousEntry.mediaId
                selectedTrack = previousEntry.playlistTrack
                previewCurrentTrack = previousEntry.playlistTrack
                previewCurrentPlaylistId = previousEntry.playlistId
                previousEntry.playlistMode?.let { inputMode = it }
                status = "正在返回刚才播放的歌曲：《${previousEntry.song.title}》。"
                playPreviewRef.value(previousEntry.song)
            }
        } else when {
            isResolvingUrl || isDownloading ||
                (isSearchingFlac && adjacentPreviewSearchJob?.isActive != true) -> {
                status = "正在准备当前歌曲，请稍候。"
            }
            activeSong == null -> status = "当前没有正在播放的歌曲。"
            activeSong.platform == "local" -> {
                val queue = previewQueue.filter { it.platform == "local" }
                val currentIndex = queue.indexOfFirst { it.id == activeSong.id }
                val next = if (playbackMode == 1 && direction > 0 && queue.size > 1) {
                    shuffleCandidates(queue, sourceSongKey(activeSong), recentlyPlayedKeys.toSet(), sourceSongKey).randomOrNull()
                } else {
                    queue.getOrNull(currentIndex + direction)
                }
                if (next != null) {
                    status = "正在切换本地歌曲：" + next.title
                    playPreviewRef.value(next)
                } else {
                    status = if (direction < 0) "已经是本地列表第一首。" else "已经是本地列表最后一首。"
                }
            }
            previewCurrentTrack != null && previewCurrentPlaylistId != null &&
                (likedPlaylist?.id == previewCurrentPlaylistId || publicPlaylist?.id == previewCurrentPlaylistId) ->
                navigatePlaylistPreview(direction, automaticAdvance)
            else -> {
                val queue = previewQueue
                val currentIndex = queue.indexOfFirst { sourceSongKey(it) == sourceSongKey(activeSong) }
                val next = if (playbackMode == 1 && direction > 0 && queue.size > 1) {
                    shuffleCandidates(queue, sourceSongKey(activeSong), recentlyPlayedKeys.toSet(), sourceSongKey).randomOrNull()
                } else queue.getOrNull(currentIndex + direction)
                if (next != null) {
                    status = "正在切换音源队列：" + next.title
                    playPreviewRef.value(next)
                } else {
                    status = if (direction < 0) "当前队列没有上一首。" else "当前队列没有下一首。"
                }
            }
        }
    }
    val navigatePreview: (Int) -> Unit = { direction ->
        navigatePreviewAction(direction, false)
    }
    SideEffect {
        previewNavigationHandler = navigatePreviewAction
        playerConnection.setNavigationHandler { direction, automaticAdvance ->
            previewNavigationHandler?.invoke(direction, automaticAdvance)
        }
    }

    LaunchedEffect(playerConnection) {
        playerConnection.snapshot.collect { snapshot ->
            val currentId = snapshot.mediaId
            val pendingRequest = pendingPreviewRequestMediaId
            if (pendingRequest != null) {
                if (currentId == pendingRequest) {
                    pendingPreviewRequestMediaId = null
                } else {
                    // Ignore the previous media item's stop/buffering snapshots while a new
                    // user-selected song is still resolving its URI and queue command.
                    return@collect
                }
            }
            val pendingNext = queuedNextPreview
            if (
                pendingNext != null &&
                currentId == sourceSongKey(pendingNext) &&
                snapshot.playbackState != androidx.media3.common.Player.STATE_IDLE
            ) {
                val pendingTrack = queuedNextTrack
                val pendingPlaylistId = queuedNextPlaylistId
                val pendingMode = queuedNextMode
                val playbackGeneration = previewPlaybackGeneration + 1L
                previewPlaybackGeneration = playbackGeneration
                previewSong = pendingNext
                previewCurrentTrack = pendingTrack
                previewCurrentPlaylistId = pendingPlaylistId
                if (pendingMode == "local") selectedTrack = null else if (pendingTrack != null) selectedTrack = pendingTrack
                queuedNextPreview = null
                queuedNextTrack = null
                queuedNextPlaylistId = null
                queuedNextMode = null
                previewCoverUrl = snapshot.coverUrl.ifBlank { pendingNext.coverUrl }
                previewLyrics = ""
                previewTranslatedLyrics = ""
                showTranslatedPreviewLyric = floatingLyricsTranslatedByDefault
                isPreviewLyricsLoading = true
                previewPositionState.value = snapshot.positionMs
                previewDurationMs = snapshot.durationMs
                isPreviewPlaying = snapshot.isPlaying
                isPreviewLoading = snapshot.isLoading
                status = "正在播放已排入服务的下一首：《${pendingNext.title}》。"
                playbackScope.launch {
                    try {
                        val cookie = if (pendingNext.platform == "local") null else readFlacSiteCookieHeader()
                        val lyrics = withContext(Dispatchers.IO) {
                            val nativeNetEaseId = if (pendingNext.platform == "wyy" || pendingNext.platform == "netease") {
                                pendingNext.id.toLongOrNull()?.takeIf { it > 0L } ?: 0L
                            } else 0L
                            if (pendingNext.platform == "local") {
                                runCatching {
                                    LocalMusicScanner.readEmbeddedLyricsPair(context, Uri.parse(pendingNext.id))
                                }.getOrDefault(PreviewLyrics())
                            } else {
                                playbackLyricsRepository.resolveStreamLyrics(
                                    song = pendingNext,
                                    nativeNetEaseId = nativeNetEaseId,
                                    cookie = cookie,
                                    userAgent = fallbackUserAgent,
                                )
                            }
                        }
                        if (
                            previewPlaybackGeneration == playbackGeneration &&
                            previewSong?.let(sourceSongKey) == sourceSongKey(pendingNext)
                        ) {
                            previewLyrics = lyrics.original.trim()
                            previewTranslatedLyrics = lyrics.translated.trim()
                            isPreviewLyricsLoading = false
                        }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        if (previewSong?.let(sourceSongKey) == sourceSongKey(pendingNext)) {
                            isPreviewLyricsLoading = false
                            captureError("获取下一首歌词", error)
                        }
                    }
                }
            } else if (
                shouldAdoptServicePlaybackUi(
                    snapshot = snapshot,
                    activeMediaId = previewSong?.let { it.platform + ":" + it.id },
                    pendingRequestMediaId = pendingPreviewRequestMediaId,
                )
            ) {
                val serviceMediaId = currentId ?: return@collect
                val platformPrefix = snapshot.platform + ":"
                if (serviceMediaId.startsWith(platformPrefix) && serviceMediaId.length > platformPrefix.length) {
                    val restoredSong = FlacSiteSong(
                        id = serviceMediaId.removePrefix(platformPrefix),
                        platform = snapshot.platform,
                        title = snapshot.title,
                        artist = snapshot.artist,
                        album = snapshot.album,
                        sign = "",
                        time = "",
                        coverUrl = snapshot.coverUrl,
                        durationMs = snapshot.durationMs.toLong(),
                    )
                    previewSong = restoredSong
                    previewCoverUrl = snapshot.coverUrl
                    previewCurrentTrack = snapshot.trackId?.let { id -> knownTracks.firstOrNull { it.id == id } }
                    previewCurrentPlaylistId = snapshot.playlistId
                    previewLyrics = ""
                    previewTranslatedLyrics = ""
                    showTranslatedPreviewLyric = floatingLyricsTranslatedByDefault
                    isPreviewLyricsLoading = true
                    previewPositionState.value = snapshot.positionMs
                    previewDurationMs = snapshot.durationMs
                    isPreviewPlaying = snapshot.isPlaying
                    isPreviewLoading = snapshot.isLoading
                    val restoreGeneration = previewPlaybackGeneration + 1L
                    previewPlaybackGeneration = restoreGeneration
                    status = if (snapshot.isPlaying) {
                        "已从播放服务恢复《${snapshot.title}》的播放状态。"
                    } else {
                        "已恢复《${snapshot.title}》的播放位置。"
                    }
                    playbackScope.launch {
                        var expectedKey = sourceSongKey(restoredSong)
                        try {
                            val cookie = if (restoredSong.platform == "local") null else readFlacSiteCookieHeader()
                            val isHiCnSong = restoredSong.platform != "local" &&
                                !restoredSong.platform.startsWith("gd:")
                            val refreshedSong = if (isHiCnSong) {
                                withContext(Dispatchers.IO) {
                                    val keywords = gdStudioSearchKeywords(
                                        listOf(restoredSong.title, restoredSong.artist)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" "),
                                        restoredSong.title,
                                    )
                                    var matched: FlacSiteSong? = null
                                    for (keyword in keywords) {
                                        val candidates = try {
                                            flacProvider.search(
                                                keyword = keyword,
                                                platform = MusicSourceConfig.normalizePlatform(restoredSong.platform),
                                                cookie = cookie,
                                                userAgent = fallbackUserAgent,
                                                backend = MusicSourceConfig.BACKEND_FLAC_SITE,
                                                forceRefresh = true,
                                                allowSecondaryKeyword = false,
                                            )
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (_: Exception) {
                                            emptyList()
                                        }
                                        matched = selectRestoredSourceCandidate(restoredSong, candidates)
                                        if (matched != null) break
                                    }
                                    matched
                                }
                            } else {
                                null
                            }
                            if (previewPlaybackGeneration != restoreGeneration ||
                                previewSong?.let(sourceSongKey) != sourceSongKey(restoredSong)
                            ) return@launch
                            if (isHiCnSong && refreshedSong == null) {
                                isPreviewLyricsLoading = false
                                return@launch
                            }
                            val activeSong = refreshedSong ?: restoredSong
                            expectedKey = sourceSongKey(activeSong)
                            if (activeSong != restoredSong) previewSong = activeSong
                            val lyrics = withContext(Dispatchers.IO) {
                                val nativeNetEaseId = if (activeSong.platform == "wyy" || activeSong.platform == "netease") {
                                    activeSong.id.toLongOrNull()?.takeIf { it > 0L } ?: 0L
                                } else 0L
                                if (activeSong.platform == "local") {
                                    runCatching {
                                        LocalMusicScanner.readEmbeddedLyricsPair(context, Uri.parse(activeSong.id))
                                    }.getOrDefault(PreviewLyrics())
                                } else {
                                    playbackLyricsRepository.resolveStreamLyrics(
                                        song = activeSong,
                                        nativeNetEaseId = nativeNetEaseId,
                                        cookie = cookie,
                                        userAgent = fallbackUserAgent,
                                    )
                                }
                            }
                            if (
                                previewPlaybackGeneration == restoreGeneration &&
                                previewSong?.let(sourceSongKey) == expectedKey
                            ) {
                                previewLyrics = lyrics.original.trim()
                                previewTranslatedLyrics = lyrics.translated.trim()
                                isPreviewLyricsLoading = false
                            }
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            if (previewSong?.let(sourceSongKey) == expectedKey) {
                                isPreviewLyricsLoading = false
                                captureError("恢复当前歌曲歌词", error)
                            }
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(playerConnection, previewSong?.platform, previewSong?.id) {
        var lastCompletedMediaId: String? = null
        var lastStartedMediaId: String? = null
        var lastFailureEventId = 0L
        playerConnection.snapshot.collect { snapshot ->
            val activeSong = previewSong
            val activeKey = activeSong?.let(sourceSongKey)
            val localFailureMatches = activeSong?.platform == "local" &&
                activeKey != null && snapshot.failureSourceKey == activeKey
            if (activeSong == null || activeKey == null ||
                (snapshot.mediaId != activeKey && !localFailureMatches)
            ) {
                lastCompletedMediaId = null
                lastStartedMediaId = null
                return@collect
            }

            if (activeSong.platform == "local" &&
                shouldFinishLocalPlaybackLoading(snapshot, activeKey)
            ) {
                isPreviewLoading = false
                isPreviewLyricsLoading = false
            }

            if (snapshot.isPlaying && lastStartedMediaId != activeKey) {
                lastStartedMediaId = activeKey
                if (previewUrlRetryAttemptedSongKey == activeKey) previewUrlRetryAttemptedSongKey = null
                if (previewResolveRetryAttemptedSongKey == activeKey) previewResolveRetryAttemptedSongKey = null
                val currentHistoryEntry = PreviewPlaybackHistoryEntry(
                    mediaId = activeKey,
                    song = activeSong,
                    playlistTrack = previewCurrentTrack,
                    playlistId = previewCurrentPlaylistId,
                    playlistMode = when (previewCurrentPlaylistId) {
                        likedPlaylist?.id -> "liked"
                        publicPlaylist?.id -> "playlist"
                        else -> null
                    },
                )
                if (lastStartedPreviewHistoryEntry?.mediaId != activeKey) {
                    if (skipHistoryPushForMediaId == activeKey) {
                        skipHistoryPushForMediaId = null
                    } else {
                        lastStartedPreviewHistoryEntry?.takeIf { it.mediaId != activeKey }?.let { previous ->
                            previewPlaybackHistory = (previewPlaybackHistory + previous).takeLast(64)
                        }
                    }
                    lastStartedPreviewHistoryEntry = currentHistoryEntry
                }
                pendingPreviewTrace?.takeIf { it.mediaId == activeKey }?.let { trace ->
                    RecentOperationTrace.record(
                        trace.startedAtNanos, trace.service, trace.platform,
                        "试听", "Media3", "开始播放", trace.sourceType,
                    )
                    pendingPreviewTrace = null
                }
                recentlyPlayedKeys = rememberRecentTrackKeys(
                    previousKeys = recentlyPlayedKeys,
                    sourceKey = activeKey,
                    playlistMode = inputMode.takeIf { previewCurrentTrack != null && previewCurrentPlaylistId != null },
                    playlistId = previewCurrentPlaylistId,
                    trackId = previewCurrentTrack?.id,
                )
                val activePlaylist = when (previewCurrentPlaylistId) {
                    likedPlaylist?.id -> likedPlaylist
                    publicPlaylist?.id -> publicPlaylist
                    else -> null
                }
                val activeTrack = previewCurrentTrack
                val position = if (activePlaylist != null && activeTrack != null) {
                    findPlaylistTrackPosition(activeTrack.id, activePlaylist, pageCache, inputMode)
                } else null
                if (activePlaylist != null && position != null) {
                    val positionKey = "$inputMode:${activePlaylist.id}"
                    recentPlaylistPositions = recentPlaylistPositions.toMutableMap().apply {
                        val updated = (get(positionKey).orEmpty().filterNot { it == position } + position).takeLast(12)
                        put(positionKey, updated)
                    }
                }
                status = "正在播放《${activeSong.title}》。"
            }

            if (snapshot.failureEventId > lastFailureEventId &&
                snapshot.failureSourceKey == activeKey &&
                !snapshot.failureKind.isNullOrBlank()
            ) {
                lastFailureEventId = snapshot.failureEventId
                val summary = snapshot.failureSummary?.takeIf { it.isNotBlank() } ?: "音源播放失败"
                isPreviewPlaying = false
                isPreviewLoading = false
                isPreviewLyricsLoading = false
                if (snapshot.retryRecommended && previewUrlRetryAttemptedSongKey != activeKey) {
                    RecentOperationTrace.record(
                        RecentOperationTrace.start(),
                        if (activeSong.platform == "local") "本地文件" else if (activeSong.platform.startsWith("gd:")) "GD Studio" else "hi.cn",
                        if (activeSong.platform == "local") "local" else activeSong.platform.removePrefix("gd:"),
                        "试听", "Media3", "播放失败",
                        if (activeSong.platform == "local") "本地文件" else "在线试听流",
                    )
                    previewUrlRetryAttemptedSongKey = activeKey
                    status = "试听流读取失败，正在刷新直链并自动重试一次……"
                    playbackScope.launch {
                        try {
                            delay(650)
                            downloadUrlRepository.invalidateDownloadUrl(
                                activeSong, PREVIEW_AUDIO_FORMAT, PREVIEW_AUDIO_BITRATE,
                            )
                            if (previewSong?.let(sourceSongKey) == activeKey) {
                                isPreviewLoading = false
                                playPreviewRef.value(activeSong)
                            }
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            if (previewSong?.let(sourceSongKey) == activeKey) {
                                isPreviewLoading = false
                                status = "刷新试听直链失败：" +
                                    (error.message?.takeIf { it.isNotBlank() } ?: "请稍后重试")
                                captureError("刷新试听直链", error)
                            }
                        }
                    }
                } else {
                    status = if (activeSong.platform == "local") {
                        "本地音乐播放失败：《${activeSong.title}》：" + summary
                    } else {
                        "试听失败：" + summary
                    }
                    RecentOperationTrace.record(
                        RecentOperationTrace.start(),
                        if (activeSong.platform == "local") "本地文件" else "Media3",
                        if (activeSong.platform == "local") "local" else inputMode,
                        "试听", "MediaController", "播放失败",
                        if (activeSong.platform == "local") "本地文件" else "在线试听流",
                    )
                    captureError(
                        if (activeSong.platform == "local") "本地文件读取或访问权限失败" else "试听音源",
                        IOException(summary),
                    )
                }
            }

            if (snapshot.playbackState == androidx.media3.common.Player.STATE_ENDED &&
                lastCompletedMediaId != activeKey &&
                playbackMode != 2
            ) {
                lastCompletedMediaId = activeKey
                isPreviewPlaying = false
                isPreviewLoading = false
                previewPositionState.value = previewDurationMs
                val pendingNext = queuedNextPreview
                if (pendingNext != null) {
                    val pendingTrack = queuedNextTrack
                    val pendingPlaylistId = queuedNextPlaylistId
                    val pendingMode = queuedNextMode
                    queuedNextPreview = null
                    queuedNextTrack = null
                    queuedNextPlaylistId = null
                    queuedNextMode = null
                    if (pendingMode == "local") {
                        selectedTrack = null
                        previewCurrentTrack = null
                        previewCurrentPlaylistId = null
                    } else {
                        selectedTrack = pendingTrack
                        previewCurrentTrack = pendingTrack
                        previewCurrentPlaylistId = pendingPlaylistId
                    }
                    status = "正在播放已排队的下一首：《${pendingNext.title}》。"
                    playPreviewRef.value(pendingNext)
                } else {
                    // The Media3 service issues one queue-aware automatic-next request when
                    // the current service item ends. Avoid issuing a second app-side request.
                    status = "《${activeSong.title}》播放结束，正在检查下一首。"
                }
            } else if (snapshot.playbackState != androidx.media3.common.Player.STATE_ENDED) {
                lastCompletedMediaId = null
            }
        }
    }
    val filteredLocalMusicTracks = remember(localMusicTracks, localMusicFilter, localMusicSortMode) {
        sortLocalMusicItems(
            items = localMusicTracks.filter {
                localMusicFilter.isBlank() || it.title.contains(localMusicFilter, true) ||
                    it.artist.contains(localMusicFilter, true) || it.album.contains(localMusicFilter, true)
            },
            mode = localMusicSortMode,
            modifiedAtMs = { it.modifiedAtMs },
            title = { it.title },
        )
    }
    // Local music uses LazyColumn's own virtualization; there is no separate page slice.
    val playlistTabVisibleTracks = remember(
        playlistTabPlaylist,
        playlistTabInputMode,
        playlistTabFilterText,
        playlistTabKnownTracks,
        filteredPlaylistTabTracks,
        playlistTrackSortMode,
    ) {
        val current = playlistTabPlaylist ?: return@remember emptyList()
        val baseTracks = if (playlistTabFilterText.isNotBlank()) {
            filteredPlaylistTabTracks
        } else {
            playlistTabKnownTracks.take(current.totalTrackCount)
        }
        sortPlaylistTracks(baseTracks, playlistTrackSortMode)
    }
    // Selection now covers the rows actually present in the continuous lists.
    val visiblePlaylistSelectionTracks = filteredKnownTracks
    val visibleSourceSelectionSongs = flacResults
    val visibleLocalSelectionTracks = filteredLocalMusicTracks
    val selectedPlaylistBatchTracks = remember(knownTracks, selectedPlaylistTrackIds) {
        knownTracks.filter { it.id in selectedPlaylistTrackIds }
    }
    val selectedSourceBatchSongs = remember(flacResults, selectedSourceKeys) {
        flacResults.filter { sourceSelectionKey(it) in selectedSourceKeys }
    }
    val selectedLocalBatchTracks = remember(localMusicTracks, selectedLocalUris) {
        localMusicTracks.filter { it.uri.toString() in selectedLocalUris }
    }

    val buildDownloadSourceRequest: (FlacSiteSong, MusicTrack?, PublicPlaylist?) -> DownloadSourceRequest = { song, track, playlistSnapshot ->
        DownloadSourceRequest(
            song = song,
            cookie = readFlacSiteCookieHeader(),
            userAgent = fallbackUserAgent,
            track = track ?: metadataTrackForSource(song),
            namingFormat = namingFormat,
            selectedQuality = selectedQuality,
            writeAudioTags = writeAudioTags,
            downloadLyrics = downloadLyrics,
            saveWordByWordLyrics = saveWordByWordLyrics,
            saveTranslatedLyrics = saveTranslatedLyrics,
            saveRomanizationLyrics = saveRomanizationLyrics,
            folderRule = folderRule,
            playlist = playlistSnapshot,
            destinationTreeUri = destinationTreeUri,
        )
    }


    val startSelectedBatchDownload: () -> Unit = {
        if (isPreparingPlaylistBatch || downloadBatchState.isRunning || localTagBatchRunning || isSearchingFlac || isResolvingUrl || isDownloading) {
            status = "当前已有批量或下载任务正在执行。"
        } else {
            when (batchSelectionMode) {
                "source" -> {
                    val items = selectedSourceBatchSongs.map { song ->
                        val matchedPlaylistTrack = selectedTrack?.takeIf { track ->
                            bestFlacTrackMatch(track, listOf(song)) != null
                        }
                        DownloadBatchWorkItem(
                            title = song.title,
                            request = buildDownloadSourceRequest(
                                song,
                                matchedPlaylistTrack ?: metadataTrackForSource(song),
                                if (matchedPlaylistTrack != null) playlist else null,
                            ),
                        )
                    }
                    activeDownloadDestinationName = destinationFolderName
                    downloadViewModel.startBatch(items)
                    status = "已开始批量下载 " + items.size + " 个音源候选。"
                }
                "playlist" -> {
                    val tracks = selectedPlaylistBatchTracks
                    if (tracks.isEmpty()) {
                        status = "请先选择已加载的歌单歌曲。"
                    } else {
                        isPreparingPlaylistBatch = true
                        status = "正在为 " + tracks.size + " 首已选歌曲逐首核对音源……"
                        playlistBatchPreparationJob = scope.launch {
                            val items = mutableListOf<DownloadBatchWorkItem>()
                            try {
                                for ((index, track) in tracks.withIndex()) {
                                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                    status = "正在核对批量下载音源 " + (index + 1) + "/" + tracks.size + "：《" + track.title + "》"
                                    try {
                                        val keyword = listOf(track.title, track.artists)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" ")
                                        val matches = musicSearchViewModel.search(
                                            MusicSearchRequest(
                                                keyword = keyword,
                                                platform = flacPlatform,
                                                backend = sourceProvider,
                                                cookie = readFlacSiteCookieHeader(),
                                                userAgent = fallbackUserAgent,
                                                fallbackKeyword = track.title,
                                            ),
                                        ).await()
                                        val match = bestFlacTrackMatch(track, matches)
                                        if (match == null) {
                                            items += DownloadBatchWorkItem(
                                                title = track.title,
                                                skippedReason = if (matches.isEmpty()) {
                                                    "没有找到可用音源，已跳过。"
                                                } else {
                                                    "候选版本无法确认唯一匹配项，为避免下载错歌已跳过。"
                                                },
                                            )
                                        } else {
                                            items += DownloadBatchWorkItem(
                                                title = track.title,
                                                request = buildDownloadSourceRequest(match.song, track, playlist),
                                            )
                                        }
                                    } catch (error: CancellationException) {
                                        throw error
                                    } catch (error: Exception) {
                                        items += DownloadBatchWorkItem(
                                            title = track.title,
                                            failedReason = error.message?.takeIf { it.isNotBlank() } ?: "音源搜索失败。",
                                        )
                                    }
                                }
                                musicSearchViewModel.clearResults()
                                activeDownloadDestinationName = destinationFolderName
                                downloadViewModel.startBatch(items)
                                status = "音源核对完成，开始逐首批量下载 " + items.size + " 项。"
                            } catch (error: CancellationException) {
                                status = "批量音源核对已取消，尚未开始下载。"
                            } finally {
                                musicSearchViewModel.clearResults()
                                isPreparingPlaylistBatch = false
                                playlistBatchPreparationJob = null
                            }
                        }
                    }
                }
                else -> status = "请选择歌单歌曲或搜歌候选后再批量下载。"
            }
        }
    }

    val stopSelectedBatch: () -> Unit = {
        if (isPreparingPlaylistBatch) playlistBatchPreparationJob?.cancel()
        if (downloadBatchState.isRunning) downloadViewModel.cancel()
        status = "正在取消批量任务……"
    }

    var localTagBatchTotal by remember { mutableStateOf(0) }
    var localTagBatchCompleted by remember { mutableStateOf(0) }
    var writableLocalTreeUri by remember(localMusicFolderUri) { mutableStateOf<Uri?>(null) }
    var pendingLocalTagWritableTracks by remember { mutableStateOf<List<LocalAudioTrack>>(emptyList()) }
    var pendingMediaStoreTagTracks by remember { mutableStateOf<List<LocalAudioTrack>>(emptyList()) }
    var pendingLocalTagSkipResults by remember { mutableStateOf<List<LocalTagBatchItemResult>>(emptyList()) }
    val localTagBatchWriter = remember(context, metadataProvider) {
        LocalTagBatchWriter(metadataProvider, AndroidLocalTagBatchFileAccess(context))
    }

    val isTrackInTree: (Uri, Uri) -> Boolean = { fileUri, treeUri ->
        runCatching {
            fileUri.scheme == "content" &&
                treeUri.scheme == "content" &&
                fileUri.authority == treeUri.authority &&
                run {
                    val documentId = DocumentsContract.getDocumentId(fileUri)
                    val treeId = DocumentsContract.getTreeDocumentId(treeUri)
                    documentId == treeId || documentId.startsWith(treeId + "/")
                }
        }.getOrDefault(false)
    }
    val hasPersistedWriteGrant: (Uri) -> Boolean = { treeUri ->
        context.contentResolver.persistedUriPermissions.any { permission ->
            permission.uri == treeUri && permission.isWritePermission
        }
    }

    var runLocalTagBatch by remember {
        mutableStateOf<(List<LocalAudioTrack>, List<LocalTagBatchItemResult>) -> Unit>({ _, _ -> })
    }
    var requestMediaStoreTagWrite by remember {
        mutableStateOf<(List<LocalAudioTrack>, List<LocalTagBatchItemResult>) -> Unit>({ _, _ -> })
    }

    val mediaStoreTagWriteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            runLocalTagBatch(
                pendingLocalTagWritableTracks + pendingMediaStoreTagTracks,
                pendingLocalTagSkipResults,
            )
        } else {
            val denied = pendingMediaStoreTagTracks.map { track ->
                LocalTagBatchItemResult(
                    uri = track.uri,
                    title = track.title,
                    status = LocalTagBatchStatus.SKIPPED,
                    message = "未授予系统写入权限，文件未修改。",
                )
            }
            runLocalTagBatch(pendingLocalTagWritableTracks, pendingLocalTagSkipResults + denied)
        }
    }

    val localTagTreeWritePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        val expectedTree = localMusicFolderUri
        val isSameTree = uri != null && expectedTree != null && runCatching {
            uri.authority == expectedTree.authority &&
                DocumentsContract.getTreeDocumentId(uri) == DocumentsContract.getTreeDocumentId(expectedTree)
        }.getOrDefault(false)
        if (uri == null || !isSameTree) {
            val denied = pendingLocalTagTracks.filter { track ->
                expectedTree != null && isTrackInTree(track.uri, expectedTree)
            }.map { track ->
                LocalTagBatchItemResult(
                    uri = track.uri,
                    title = track.title,
                    status = LocalTagBatchStatus.SKIPPED,
                    message = "未重新授权同一个 SAF 文件夹，文件未修改。",
                )
            }
            requestMediaStoreTagWrite(
                pendingLocalTagTracks.filterNot { track -> denied.any { it.uri == track.uri } },
                pendingLocalTagSkipResults + denied,
            )
        } else {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri!!,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
                if (hasPersistedWriteGrant(uri)) {
                    writableLocalTreeUri = uri
                    requestMediaStoreTagWrite(pendingLocalTagTracks, pendingLocalTagSkipResults)
                } else {
                    val denied = pendingLocalTagTracks.filter { isTrackInTree(it.uri, expectedTree!!) }.map { track ->
                        LocalTagBatchItemResult(
                            uri = track.uri,
                            title = track.title,
                            status = LocalTagBatchStatus.SKIPPED,
                            message = "系统没有授予 SAF 写权限，文件未修改。",
                        )
                    }
                    requestMediaStoreTagWrite(
                        pendingLocalTagTracks.filterNot { track -> denied.any { it.uri == track.uri } },
                        pendingLocalTagSkipResults + denied,
                    )
                }
            } catch (error: Exception) {
                val denied = pendingLocalTagTracks.filter { isTrackInTree(it.uri, expectedTree!!) }.map { track ->
                    LocalTagBatchItemResult(
                        uri = track.uri,
                        title = track.title,
                        status = LocalTagBatchStatus.FAILED,
                        message = error.message?.takeIf { it.isNotBlank() } ?: "取得 SAF 写权限失败。",
                    )
                }
                requestMediaStoreTagWrite(
                    pendingLocalTagTracks.filterNot { track -> denied.any { it.uri == track.uri } },
                    pendingLocalTagSkipResults + denied,
                )
            }
        }
    }

    runLocalTagBatch = { writableTracks, skippedResults ->
        localTagResults = skippedResults
        localTagBatchCompleted = skippedResults.size
        localTagBatchTotal = writableTracks.size + skippedResults.size
        localTagBatchRunning = true
        localTagJob = scope.launch {
            val finished = skippedResults.toMutableList()
            try {
                for ((index, track) in writableTracks.withIndex()) {
                    try {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        status = "正在补全标签 " + (index + 1) + "/" + writableTracks.size + "：《" + track.title + "》"
                        finished += localTagBatchWriter.write(track)
                    } catch (error: CancellationException) {
                        finished += LocalTagBatchItemResult(
                            uri = track.uri,
                            title = track.title,
                            status = LocalTagBatchStatus.CANCELED,
                            message = "任务已取消；当前文件的临时写入和恢复流程已完成。",
                        )
                        writableTracks.drop(index + 1).forEach { remaining ->
                            finished += LocalTagBatchItemResult(
                                uri = remaining.uri,
                                title = remaining.title,
                                status = LocalTagBatchStatus.CANCELED,
                                message = "批量任务已取消，尚未开始。",
                            )
                        }
                        break
                    } catch (error: Exception) {
                        finished += LocalTagBatchItemResult(
                            uri = track.uri,
                            title = track.title,
                            status = LocalTagBatchStatus.FAILED,
                            message = error.message?.takeIf { it.isNotBlank() } ?: "标签补全失败。",
                        )
                    }
                    localTagResults = finished.toList()
                    localTagBatchCompleted = finished.size
                }
            } finally {
                localTagResults = finished.toList()
                localTagBatchCompleted = finished.size
                localTagBatchRunning = false
                localTagJob = null
                status = "批量标签补全结束：成功 " +
                    finished.count { it.status == LocalTagBatchStatus.SUCCESS } +
                    "，跳过 " + finished.count { it.status == LocalTagBatchStatus.SKIPPED } +
                    "，失败 " + finished.count { it.status == LocalTagBatchStatus.FAILED } +
                    "，取消 " + finished.count { it.status == LocalTagBatchStatus.CANCELED } + "。"
            }
        }
    }

    requestMediaStoreTagWrite = { tracks, skippedResults ->
        val tree = writableLocalTreeUri ?: localMusicFolderUri
        val safTracks = if (tree != null && hasPersistedWriteGrant(tree)) {
            tracks.filter { isTrackInTree(it.uri, tree) }
        } else emptyList()
        val needsSafGrant = tree != null && tracks.any { isTrackInTree(it.uri, tree) } && !hasPersistedWriteGrant(tree)
        val directFileTracks = tracks.filter { track ->
            track.uri.scheme == "file" && runCatching { File(track.uri.path.orEmpty()).canWrite() }.getOrDefault(false)
        }
        val mediaStoreTracks = tracks.filter { track ->
            track.uri.scheme == "content" &&
                track.uri.authority == MediaStore.AUTHORITY &&
                !safTracks.any { it.uri == track.uri }
        }
        val unsupportedTracks = tracks.filterNot { track ->
            directFileTracks.any { it.uri == track.uri } ||
                safTracks.any { it.uri == track.uri } ||
                mediaStoreTracks.any { it.uri == track.uri } ||
                (tree != null && needsSafGrant && isTrackInTree(track.uri, tree))
        }
        val unsupportedResults = unsupportedTracks.map { track ->
            LocalTagBatchItemResult(
                uri = track.uri,
                title = track.title,
                status = LocalTagBatchStatus.SKIPPED,
                message = "文件不属于可写的 SAF 文件夹或 MediaStore，未尝试覆盖。",
            )
        }
        val baseSkipped = skippedResults + unsupportedResults

        if (needsSafGrant) {
            pendingLocalTagTracks = tracks.filterNot { track -> unsupportedTracks.any { it.uri == track.uri } }
            pendingLocalTagSkipResults = baseSkipped
            localTagTreeWritePicker.launch(tree)
        } else {
            val writable = directFileTracks + safTracks
            if (mediaStoreTracks.isEmpty()) {
                runLocalTagBatch(writable, baseSkipped)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pendingLocalTagWritableTracks = writable
                pendingMediaStoreTagTracks = mediaStoreTracks
                pendingLocalTagSkipResults = baseSkipped
                runCatching {
                    val request = MediaStore.createWriteRequest(
                        context.contentResolver,
                        mediaStoreTracks.map { it.uri },
                    )
                    mediaStoreTagWriteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                }.onFailure { error ->
                    val failed = mediaStoreTracks.map { track ->
                        LocalTagBatchItemResult(
                            uri = track.uri,
                            title = track.title,
                            status = LocalTagBatchStatus.FAILED,
                            message = error.message?.takeIf { it.isNotBlank() } ?: "无法申请 MediaStore 写权限。",
                        )
                    }
                    runLocalTagBatch(writable, baseSkipped + failed)
                }
            } else {
                val denied = mediaStoreTracks.map { track ->
                    LocalTagBatchItemResult(
                        uri = track.uri,
                        title = track.title,
                        status = LocalTagBatchStatus.SKIPPED,
                        message = "当前 Android 版本无法取得逐文件 MediaStore 写授权，未修改文件。",
                    )
                }
                runLocalTagBatch(writable, baseSkipped + denied)
            }
        }
    }

    val beginLocalTagBatchAfterConsent: () -> Unit = {
        pendingLocalTagTracks = selectedLocalBatchTracks
        pendingLocalTagSkipResults = emptyList()
        requestMediaStoreTagWrite(selectedLocalBatchTracks, emptyList())
    }

    LaunchedEffect(downloadBatchState.isRunning, downloadBatchState.total) {
        if (!downloadBatchState.isRunning && downloadBatchState.total > 0) {
            showDownloadBatchResults = true
        }
    }
    LaunchedEffect(localTagBatchRunning, localTagBatchTotal) {
        if (!localTagBatchRunning && localTagBatchTotal > 0) {
            showLocalTagResults = true
        }
    }

    val clearBatchSelection: () -> Unit = {
        batchSelectionMode = null
        selectedPlaylistTrackIds = emptySet()
        selectedSourceKeys = emptySet()
        selectedLocalUris = emptySet()
    }

    val pageItemCount = if (inputMode == "local") filteredLocalMusicTracks.size
        else if (filterText.isBlank()) playlist?.totalTrackCount ?: 0 else filteredKnownTracks.size
    val pageCount = maxOf(1, (pageItemCount + pageSize - 1) / pageSize)
    var autoLoadRequestedPage by remember(playlistTabInputMode, playlistTabPlaylist?.id) {
        mutableStateOf(1)
    }
    var autoLoadFailedPage by remember(playlistTabInputMode, playlistTabPlaylist?.id) {
        mutableStateOf<Int?>(null)
    }
    val navigateMainTab: (String) -> Unit = { tab ->
        when (tab) {
            MusicMetaMainTab.LOCAL -> {
                if (inputMode != "local") {
                    appState.lastPlaylistInputMode.value = inputMode
                    inputMode = "local"
                    folderPreferences.edit().putString("input_mode", "local").apply()
                    jumpPageInput = localCurrentPage.toString()
                }
            }
            MusicMetaMainTab.PLAYLIST -> {
                if (inputMode == "local") {
                    val restoreMode = appState.lastPlaylistInputMode.value
                        .takeIf { it in setOf("playlist", "liked", "search") } ?: "playlist"
                    inputMode = restoreMode
                    folderPreferences.edit().putString("input_mode", restoreMode).apply()
                    jumpPageInput = when (restoreMode) {
                        "liked" -> likedCurrentPage
                        else -> publicCurrentPage
                    }.toString()
                }
            }
        }
        if (tab in setOf(MusicMetaMainTab.PLAYLIST, MusicMetaMainTab.LOCAL, MusicMetaMainTab.SETTINGS) &&
            currentMainTab != tab
        ) {
            tabNavController.navigate(tab) {
                launchSingleTop = true
                restoreState = true
                popUpTo(tabNavController.graph.startDestinationId) {
                    saveState = true
                }
            }
        }
    }

    val switchInputMode: (String) -> Unit = { mode ->
        if (mode == "local") {
            navigateMainTab(MusicMetaMainTab.LOCAL)
        } else if (mode in setOf("playlist", "liked", "search") && mode != inputMode && !busy) {
            focusManager.clearFocus()
            inputMode = mode
            batchSelectionMode = null
            selectedPlaylistTrackIds = emptySet()
            selectedSourceKeys = emptySet()
            selectedLocalUris = emptySet()
            appState.lastPlaylistInputMode.value = mode
            folderPreferences.edit().putString("input_mode", mode).apply()
            jumpPageInput = (if (mode == "liked") likedCurrentPage else publicCurrentPage).toString()
            selectedTrack = null
            musicSearchViewModel.clearResults()
            manualSourceSearchActive = false
            status = when (mode) {
                "search" -> "直接搜歌：输入歌名或歌手搜索音源。"
                "liked" -> if (likedPlaylist != null) "已切换到红心歌单。" else "输入网易云用户 ID 同步红心歌单。"
                else -> if (publicPlaylist != null) "已切换到公开歌单。" else "输入公开歌单链接或 ID 开始。"
            }
            navigateMainTab(MusicMetaMainTab.PLAYLIST)
        }
    }

    val requestPage: (Int, Boolean) -> Unit = { requestedPage, appendOnly ->
        focusManager.clearFocus()
        autoLoadFailedPage = null
        val current = playlist
        if (current != null && !busy) {
            val requestedTargetPage = requestedPage.coerceIn(1, pageCount)
            val nextContiguousPage = (knownTracks.size / pageSize) + 1
            val targetPage = if (appendOnly) {
                minOf(requestedTargetPage, nextContiguousPage)
            } else {
                requestedTargetPage
            }
            val pageChanged = targetPage != currentPage
            setCurrentPage(targetPage)
            jumpPageInput = targetPage.toString()
            if (!appendOnly) {
                if (pageChanged) scope.launch { listState.scrollToItem(6) }
                selectedTrack = null
                musicSearchViewModel.clearResults()
            }

            if (filterText.isBlank()) {
                val offset = (targetPage - 1) * pageSize
                val needed = minOf(pageSize, maxOf(0, current.totalTrackCount - offset))
                // A cache key alone does not prove that a full, contiguous batch exists.
                val alreadyLoaded = offset + needed <= knownTracks.size
                if (!alreadyLoaded && needed > 0) {
                    val targetMode = inputMode
                    val batchOffset = offset
                    status = "正在加载更多歌曲……"
                    scope.launch {
                        try {
                            playlistViewModel.loadBatch(
                                mode = targetMode,
                                playlistId = current.id,
                                offset = batchOffset,
                                limit = 100,
                            ).await()
                            val activePlaylist = if (targetMode == "liked") likedPlaylist else publicPlaylist
                            if (inputMode == targetMode && activePlaylist?.id == current.id) {
                                status = "已载入更多歌曲。"
                            }
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            val detail = error.message?.takeIf { it.isNotBlank() } ?: "网络或接口暂不可用"
                            val activePlaylist = if (targetMode == "liked") likedPlaylist else publicPlaylist
                            if (inputMode == targetMode && activePlaylist?.id == current.id) {
                                autoLoadFailedPage = targetPage
                                status = "加载更多歌曲失败：" + detail + "。可在列表底部重试。"
                                captureError("加载歌单曲目", error)
                            }
                        }
                    }
                } else {
                    status = "已载入更多歌曲。"
                }
            }
        }
    }

    LaunchedEffect(playlistTabInputMode, playlistTabPlaylist?.id, playlistTabKnownTracks.size) {
        autoLoadRequestedPage = (playlistTabKnownTracks.size / pageSize).coerceAtLeast(1)
    }
    LaunchedEffect(
        inputMode,
        playlistTabListState,
        playlistTabPlaylist?.id,
        playlistTabVisibleTracks.size,
        playlistTabFilterText,
        isLoadingPage,
        busy,
        autoLoadFailedPage,
    ) {
        val activePlaylist = playlistTabPlaylist
        if (inputMode == "local" || activePlaylist == null ||
            playlistTabFilterText.isNotBlank() || autoLoadFailedPage != null
        ) {
            return@LaunchedEffect
        }
        snapshotFlow {
            val layout = playlistTabListState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible >= 0 && layout.totalItemsCount > 0 &&
                lastVisible >= layout.totalItemsCount - 8
        }.collect { nearEnd ->
            val current = playlistTabPlaylist ?: return@collect
            if (!nearEnd || busy || isLoadingPage ||
                playlistTabVisibleTracks.size >= current.totalTrackCount
            ) {
                return@collect
            }
            val nextPage = (playlistTabVisibleTracks.size / pageSize) + 1
            if (nextPage > autoLoadRequestedPage) {
                autoLoadRequestedPage = nextPage
                requestPage(nextPage, true)
            }
        }
    }
    val activity = context as MainActivity
    val pendingOpenRequest = activity.pendingOverlayOpenRequest
    LaunchedEffect(
        pendingOpenRequest?.requestId,
        inputMode,
        localMusicTracks,
        isRestoringCaches,
        localMusicFilter,
        publicPlaylist?.id,
        likedPlaylist?.id,
        pageSize,
        pageCache,
        isScanningLocalMusic,
        isSyncing,
        busy,
    ) {
        val request = pendingOpenRequest ?: return@LaunchedEffect
        if (isRestoringCaches) return@LaunchedEffect
        val targetMode = request.mode.takeIf { it in setOf("local", "playlist", "liked", "search") }
            ?: if (request.playlistId > 0L && likedPlaylist?.id == request.playlistId) "liked" else "playlist"

        if (inputMode != targetMode) {
            inputMode = targetMode
            folderPreferences.edit().putString("input_mode", targetMode).apply()
            manualSourceSearchActive = false
            return@LaunchedEffect
        }

        if (targetMode == "local") {
            highlightedLocalTrackUri = request.trackId
            if (localMusicTracks.isEmpty()) {
                if (!isScanningLocalMusic) scanLocalMusic()
                return@LaunchedEffect
            }
            val targetIndex = localTrackIndexForOverlayUri(
                orderedTrackUris = filteredLocalMusicTracks.map { it.uri.toString() },
                targetUri = request.trackId,
            )
            if (targetIndex < 0) {
                status = "本地列表中没有找到正在播放的歌曲，可能文件夹已变更。"
                activity.clearOverlayOpenRequest(request.requestId)
                return@LaunchedEffect
            }
            if (localMusicFilter.isNotBlank()) {
                localMusicFilter = ""
                return@LaunchedEffect
            }
            manualSourceSearchActive = false
            val targetPage = targetIndex / pageSize + 1
            localCurrentPage = targetPage
            folderPreferences.edit().putInt("local_current_page", targetPage).apply()
            jumpPageInput = targetPage.toString()
            selectedTrack = null
            musicSearchViewModel.clearResults()
            withFrameNanos { }
            val itemIndex = 1 + targetIndex
            runCatching { localListState.animateScrollToItem(itemIndex) }
            status = "已定位到本地歌曲：" + request.title
            activity.clearOverlayOpenRequest(request.requestId)
            return@LaunchedEffect
        }

        if (targetMode == "search") {
            manualSearchQuery = request.title
            manualSourceSearchActive = flacResults.isNotEmpty()
            status = "已打开直接搜歌页：" + request.title
            withFrameNanos { }
            runCatching { searchListState.animateScrollToItem(if (manualSourceSearchActive) 2 else 0) }
            activity.clearOverlayOpenRequest(request.requestId)
            return@LaunchedEffect
        }

        val activePlaylist = if (targetMode == "liked") likedPlaylist else publicPlaylist
        if (activePlaylist == null || activePlaylist.id != request.playlistId) {
            if (busy) return@LaunchedEffect
            if (playlistInput.isBlank()) {
                status = "已打开应用，但还没有加载该歌曲所属的歌单；请先同步歌单后重新使用双指手势定位。"
                activity.clearOverlayOpenRequest(request.requestId)
                return@LaunchedEffect
            }
            syncPlaylist()
            return@LaunchedEffect
        }

        val trackId = request.trackId.toLongOrNull()
        val baseIndex = trackId?.let { id -> activePlaylist.tracks.indexOfFirst { it.id == id } } ?: -1
        val cachedIndex = if (baseIndex >= 0 || trackId == null) null else {
            pageCache.entries.asSequence()
                .filter { it.key.startsWith("$targetMode:${activePlaylist.id}:") }
                .mapNotNull { entry ->
                    val parts = entry.key.split(":")
                    val cacheSize = parts.getOrNull(2)?.toIntOrNull() ?: return@mapNotNull null
                    val cachePage = parts.getOrNull(3)?.toIntOrNull() ?: return@mapNotNull null
                    val localIndex = entry.value.indexOfFirst { it.id == trackId }
                    if (localIndex < 0) null else (cachePage - 1) * cacheSize + localIndex
                }
                .minOrNull()
        }
        val targetIndex = if (baseIndex >= 0) baseIndex else cachedIndex
        if (targetIndex != null && trackId != null) {
            highlightedPlaylistMode = targetMode
            highlightedPlaylistTrackId = trackId
        }
        if (targetIndex == null) {
            status = "已打开应用，但当前已加载的歌单页中未找到《${request.title}》。"
            activity.clearOverlayOpenRequest(request.requestId)
            return@LaunchedEffect
        }
        if (targetMode == "liked") likedFilterText = "" else publicFilterText = ""
        manualSourceSearchActive = false
        val targetPage = targetIndex / pageSize + 1
        val targetPageLoaded = targetIndex < playlistTabKnownTracks.size
        if (!targetPageLoaded) {
            requestPage(targetPage, true)
            return@LaunchedEffect
        }
        setCurrentPage(targetPage)
        jumpPageInput = targetPage.toString()
        selectedTrack = null
        musicSearchViewModel.clearResults()
        withFrameNanos { }
        runCatching { listState.animateScrollToItem(5 + targetIndex) }
        status = "已定位到歌单歌曲：" + request.title
        activity.clearOverlayOpenRequest(request.requestId)
    }

    LaunchedEffect(pageSize, inputMode, playlist?.id) {
        val current = playlist
        if (current != null && filterText.isBlank() && !busy) {
            requestPage(currentPage, true)
        }
    }

    LaunchedEffect(inputMode, playlist?.id, filterText) {
        val current = playlist
        if (current == null || filterText.isBlank() || inputMode !in setOf("playlist", "liked")) {
            playlistViewModel.cancelWholePlaylistFilter()
        } else {
            playlistViewModel.filterWholePlaylist(inputMode, current, filterText)
        }
    }

    Scaffold(
        containerColor = PageBackground,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        },
        topBar = {
            MainScreenTopBar()
        },
        bottomBar = {
            Column {
                val showSelectionToolbar =
                    currentMainTab == MusicMetaMainTab.PLAYLIST && batchSelectionMode in setOf("playlist", "source")
                val selectedCount = when (batchSelectionMode) {
                    "playlist" -> selectedPlaylistTrackIds.size
                    "source" -> selectedSourceKeys.size
                    "local" -> selectedLocalUris.size
                    else -> 0
                }
                val visibleSelectionCount = when (batchSelectionMode) {
                    "playlist" -> visiblePlaylistSelectionTracks.size
                    "source" -> visibleSourceSelectionSongs.size
                    "local" -> visibleLocalSelectionTracks.size
                    else -> 0
                }
                val anyBatchRunning = isPreparingPlaylistBatch || downloadBatchState.isRunning || localTagBatchRunning
                if (showSelectionToolbar) {
                    BatchSelectionToolbar(
                        title = when (batchSelectionMode) {
                            "playlist" -> "歌单多选"
                            "source" -> "搜歌候选多选"
                            else -> "本地曲库多选"
                        },
                        selectedCount = selectedCount,
                        visibleCount = visibleSelectionCount,
                        isRunning = anyBatchRunning,
                        progressMessage = when {
                            isPreparingPlaylistBatch -> status
                            downloadBatchState.isRunning -> downloadUiState.progressMessage
                            localTagBatchRunning -> status
                            else -> null
                        },
                        onSelectAll = {
                            when (batchSelectionMode) {
                                "playlist" -> selectedPlaylistTrackIds = selectedPlaylistTrackIds + visiblePlaylistSelectionTracks.map { it.id }.toSet()
                                "source" -> selectedSourceKeys = selectedSourceKeys + visibleSourceSelectionSongs.map { sourceSelectionKey(it) }.toSet()
                                "local" -> selectedLocalUris = selectedLocalUris + visibleLocalSelectionTracks.map { it.uri.toString() }.toSet()
                            }
                        },
                        onClear = {
                            when (batchSelectionMode) {
                                "playlist" -> selectedPlaylistTrackIds = emptySet()
                                "source" -> selectedSourceKeys = emptySet()
                                "local" -> selectedLocalUris = emptySet()
                            }
                        },
                        onExit = clearBatchSelection,
                        onBatchDownload = if (batchSelectionMode in setOf("playlist", "source")) startSelectedBatchDownload else null,
                        onBatchTagWrite = if (batchSelectionMode == "local") {
                            { showLocalTagConfirmation = true }
                        } else null,
                        onCancel = if (anyBatchRunning) {
                            {
                                if (localTagBatchRunning) localTagJob?.cancel() else stopSelectedBatch()
                            }
                        } else null,
                    )
                }
                previewSong?.let { song ->
                    MiniPlayer(
                        song = song,
                        coverUrl = previewCoverUrl.ifBlank { song.coverUrl },
                        isPlaying = isPreviewPlaying,
                        isLoading = isPreviewLoading,
                        positionMsProvider = { previewPositionState.value },
                        durationMs = previewDurationMs,
                        onOpenNowPlaying = { showNowPlayingSheet = true },
                        onPrevious = { playAdjacentPreview(-1) },
                        onTogglePlayPause = { playPreview(song) },
                        onNext = { playAdjacentPreview(1) },
                        playbackMode = playbackMode,
                        onCyclePlaybackMode = cyclePlaybackMode,
                    )
                }
                CompactMainNavigationBar(
                    currentTab = currentMainTab,
                    onNavigate = navigateMainTab,
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
        MainTabNavigationHost(
            navController = tabNavController,
            startDestination = appState.initialMainTabRoute,
            modifier = Modifier.fillMaxSize(),
            playlistContent = {
            LazyColumn(
                state = playlistTabListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, top = 6.dp, end = 12.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                playlistInputSections(
                    inputMode = playlistTabInputMode,
                    busy = busy,
                    isSyncing = isSyncing,
                    manualSearchQuery = manualSearchQuery,
                    onManualSearchQueryChange = { manualSearchQuery = it },
                    playlistInput = playlistTabInput,
                    onPlaylistInputChange = setPlaylistInput,
                    onInputModeChange = switchInputMode,
                    onInteractionHelpClick = { showInteractionHelp = true },
                    onOpenProject = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/WuLinLee/MusicMeta"))
                            )
                        }.onFailure {
                            status = "无法打开 GitHub 项目主页，请检查浏览器是否可用。"
                        }
                    },
                    onSearchSourceKeyword = searchSourceKeyword,
                    onSyncPlaylist = syncPlaylist,
                    inputModeSwipeModifier = if (currentMainTab == MusicMetaMainTab.PLAYLIST) {
                        Modifier.pointerInput(playlistTabInputMode, busy) {
                            var dragDistance = 0f
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { change, dragAmount ->
                                    dragDistance += dragAmount
                                    change.consume()
                                },
                                onDragEnd = {
                                    val modes = listOf("playlist", "liked", "search")
                                    val currentIndex = modes.indexOf(playlistTabInputMode)
                                    if (!busy && dragDistance < -72f && currentIndex in 0 until modes.lastIndex) {
                                        switchInputMode(modes[currentIndex + 1])
                                    } else if (!busy && dragDistance > 72f && currentIndex > 0) {
                                        switchInputMode(modes[currentIndex - 1])
                                    }
                                    dragDistance = 0f
                                },
                                onDragCancel = { dragDistance = 0f },
                            )
                        }
                    } else Modifier,
                )
    
                if (manualSourceSearchActive) {
                    item(key = "direct-source-results", contentType = "source-results") {
                        ManualSourceSearchPanel(
                            title = manualSearchQuery,
                            isSearching = isSearchingFlac,
                            results = flacResults,
                            platform = flacPlatform,
                            backend = sourceProvider,
                            quality = selectedQuality,
                            isResolvingUrl = isResolvingUrl,
                            isDownloading = isDownloading,
                            activeDownloadSourceKey = downloadUiState.activeSourceKey,
                            onPlatformChange = { value ->
                                if (flacPlatform != value) {
                                    persistSourcePlatform(value)
                                    searchSourceKeyword()
                                }
                            },
                            onQualityChange = setQuality,
                            onDownload = { song -> downloadManualSearchResult(song) },
                            onPlay = { song -> playPreview(song) },
                            onCopy = { song -> copySongAndArtist(song.title, song.artist) },
                            coverResolver = resolveSourceCoverUrl,
                            previewingSourceKey = previewSong?.let(sourceSongKey),
                            isPreviewPlaying = isPreviewPlaying,
                            isPreviewLoading = isPreviewLoading,
                            selectionMode = batchSelectionMode == "source",
                            selectedSourceKeys = selectedSourceKeys,
                            onEnterSelection = { song ->
                                batchSelectionMode = "source"
                                selectedSourceKeys = selectedSourceKeys + sourceSelectionKey(song)
                            },
                            onToggleSelection = { song ->
                                val key = sourceSelectionKey(song)
                                selectedSourceKeys = if (key in selectedSourceKeys) selectedSourceKeys - key else selectedSourceKeys + key
                            },
                        )
                    }
                }
    
                val currentPlaylist = playlistTabPlaylist
                if (currentPlaylist != null) {
                    playlistTrackListContent(
                        playlist = currentPlaylist,
                        filterText = playlistTabFilterText,
                        isFilteringTracks = isFilteringTracks,
                        filteredCount = filteredPlaylistTabTracks.size,
                        visibleTracks = playlistTabVisibleTracks,
                        loadedTrackCount = playlistTabKnownTracks.size,
                        sortDescription = playlistTrackSortMode.description,
                        onSortClick = {
                            val nextMode = playlistTrackSortMode.next()
                            playlistTrackSortMode = nextMode
                            folderPreferences.edit().putString("playlist_track_sort_mode", nextMode.name).apply()
                            status = if (
                                nextMode != PlaylistTrackSortMode.TITLE_A_TO_Z &&
                                playlistTabKnownTracks.isNotEmpty() &&
                                playlistTabKnownTracks.any { it.playlistAddedAtMs <= 0L }
                            ) {
                                "无法完整按加入时间排序：部分缓存歌曲缺少加入时间，请重新同步歌单。"
                            } else {
                                "歌单歌曲排序：" + nextMode.description
                            }
                        },
                        isLoadingPage = isLoadingPage,
                        loadMoreFailed = autoLoadFailedPage != null,
                        onRetryLoadMore = {
                            autoLoadFailedPage?.let { failedPage ->
                                autoLoadRequestedPage = failedPage - 1
                                requestPage(failedPage, true)
                            }
                        },
                        busy = busy,
                        isPreviewPlaying = isPreviewPlaying,
                        previewCurrentPlaylistId = previewCurrentPlaylistId,
                        previewCurrentTrack = previewCurrentTrack,
                        highlightedPlaylistMode = highlightedPlaylistMode,
                        highlightedPlaylistTrackId = highlightedPlaylistTrackId,
                        inputMode = playlistTabInputMode,
                        selectedTrackId = selectedTrack?.id,
                        onFilterTextChange = {
                            setFilterText(it)
                            selectedTrack = null
                            musicSearchViewModel.clearResults()
                        },
                        onFindSource = { track -> searchTrackSource(track, false) },
                        onFindAndPlay = { track -> searchTrackSource(track, true) },
                        onQueueNext = { track -> queueTrackForNext(track) },
                        onCopyTrack = { track -> copySongAndArtist(track.title, track.artists) },
                        selectionMode = batchSelectionMode == "playlist",
                        selectedTrackIds = selectedPlaylistTrackIds,
                        onEnterSelection = { track ->
                            batchSelectionMode = "playlist"
                            selectedPlaylistTrackIds = selectedPlaylistTrackIds + track.id
                        },
                        onToggleSelection = { track ->
                            selectedPlaylistTrackIds = if (track.id in selectedPlaylistTrackIds) selectedPlaylistTrackIds - track.id
                                else selectedPlaylistTrackIds + track.id
                        },
                        inlineSearchResultsContent = { _ ->
                            InlineSourceResultsContent(
                                isSearchingFlac = isSearchingFlac,
                                selectedTrack = selectedTrack,
                                flacResults = flacResults,
                                sourceProvider = sourceProvider,
                                flacPlatform = flacPlatform,
                                selectedQuality = selectedQuality,
                                isPreviewLoading = isPreviewLoading,
                                isPreviewPlaying = isPreviewPlaying,
                                previewingSourceKey = previewSong?.let(sourceSongKey),
                                isResolvingUrl = isResolvingUrl,
                                isDownloading = isDownloading,
                                activeDownloadSourceKey = downloadUiState.activeSourceKey,
                                onPlatformChange = { platform ->
                                    persistSourcePlatform(platform)
                                    selectedTrack?.let { searchTrackSource(it, false) }
                                },
                                onQualityChange = { quality -> setQuality(quality) },
                                onPlay = { song -> playPreview(song) },
                                onCopy = { song -> copySongAndArtist(song.title, song.artist) },
                                onDownload = { song -> downloadManualSearchResult(song) },
                                coverResolver = resolveSourceCoverUrl,
                                selectionMode = batchSelectionMode == "source",
                                selectedSourceKeys = selectedSourceKeys,
                                onEnterSelection = { song ->
                                    batchSelectionMode = "source"
                                    selectedSourceKeys = selectedSourceKeys + sourceSelectionKey(song)
                                },
                                onToggleSelection = { song ->
                                    val key = sourceSelectionKey(song)
                                    selectedSourceKeys = if (key in selectedSourceKeys) selectedSourceKeys - key
                                        else selectedSourceKeys + key
                                },
                            )
                        },
                    )
                }
            }
    
    
            },
            localContent = {
                LazyColumn(
                    state = localListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, top = 6.dp, end = 12.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                                    localMusicContent(
                                        visibleTracks = filteredLocalMusicTracks,
                                        pageTracks = filteredLocalMusicTracks,
                                        filterText = localMusicFilter,
                                        isRestoringCaches = isRestoringCaches,
                                        isScanningLocalMusic = isScanningLocalMusic,
                                        sortDescription = localMusicSortMode.description,
                                        previewSong = previewSong,
                                        isPreviewPlaying = isPreviewPlaying,
                                        highlightedTrackUri = highlightedLocalTrackUri,
                                        onFilterChange = { value ->
                                            localMusicFilter = value
                                            setCurrentPage(1)
                                            jumpPageInput = "1"
                                        },
                                        onScan = scanLocalMusic,
                                        onSortClick = {
                                            val nextMode = localMusicSortMode.next()
                                            localMusicSortMode = nextMode
                                            folderPreferences.edit().putString("local_music_sort_mode", nextMode.name).apply()
                                            setCurrentPage(1)
                                            jumpPageInput = "1"
                                            status = "本地音乐排序：" + nextMode.description
                                        },
                                        onPlayTrack = { track, visibleTracks ->
                                            val song = FlacSiteSong(
                                                track.uri.toString(),
                                                "local",
                                                track.title,
                                                track.artist,
                                                track.album,
                                                "",
                                                track.durationMs.toString(),
                                                track.coverUri,
                                            )
                                            highlightedLocalTrackUri = track.uri.toString()
                                            previewQueue = visibleTracks.map {
                                                FlacSiteSong(
                                                    it.uri.toString(),
                                                    "local",
                                                    it.title,
                                                    it.artist,
                                                    it.album,
                                                    "",
                                                    it.durationMs.toString(),
                                                    it.coverUri,
                                                )
                                            }
                                            previewCurrentTrack = null
                                            previewCurrentPlaylistId = null
                                            selectedTrack = null
                                            playPreview(song)
                                        },
                                        onQueueNext = { track, visibleTracks ->
                                            queueLocalTrackForNext(track, visibleTracks)
                                        },
                                        onCopyTrack = { title, artist ->
                                            copySongAndArtist(title, artist)
                                        },
                                    )
                    
                }
            },
            settingsContent = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "settings-home", contentType = "settings-home") {
                        MainSettingsHome(
                            permissionRequirements = permissionRequirements,
                            errorClassCount = errorReports.size,
                            errorOccurrences = errorReports.sumOf { it.count },
                            recentOperationCount = RecentOperationTrace.snapshot().size,
                            onOpenDownloadSettings = { showDownloadSettings = true },
                            onClearCache = { showClearCacheConfirm = true },
                            onOpenGuide = { showInteractionHelp = true },
                            onOpenDownloadSite = openDownloadSiteSessionPage,
                            onCopyDiagnostics = copyErrorReport,
                            onClearDiagnostics = clearDiagnostics,
                        )
                    }
                }
            },
        )

        if (showBackToTop) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 12.dp)
                    .size(42.dp)
                    .semantics { contentDescription = "回到列表顶部" }
                    .clickable {
                        scope.launch {
                            when (currentMainTab) {
                                MusicMetaMainTab.PLAYLIST -> playlistTabListState.animateScrollToItem(0)
                                MusicMetaMainTab.LOCAL -> localListState.animateScrollToItem(0)
                                else -> Unit
                            }
                        }
                    },
                shape = CircleShape,
                color = SurfaceColor,
                shadowElevation = 3.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.lucide_arrow_up),
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
        }
    }

    LaunchedEffect(previewSong?.id) {
        if (previewSong == null) showNowPlayingSheet = false
    }

    if (showNowPlayingSheet && previewSong != null) {
        val activeSong = previewSong!!
        NowPlayingSheet(
            song = activeSong,
            coverUrl = previewCoverUrl.ifBlank { activeSong.coverUrl },
            sourceLabel = previewSourceLabel(activeSong),
            isPlaying = isPreviewPlaying,
            isLoading = isPreviewLoading,
            positionMsProvider = { previewPositionState.value },
            durationMs = previewDurationMs,
            playbackMode = playbackMode,
            originalLyrics = previewLyrics,
            translatedLyrics = previewTranslatedLyrics,
            isLyricsLoading = isPreviewLyricsLoading,
            showTranslation = showTranslatedPreviewLyric,
            onDismissRequest = { showNowPlayingSheet = false },
            onPrevious = { playAdjacentPreview(-1) },
            onNext = { playAdjacentPreview(1) },
            onTogglePlayPause = { playPreview(activeSong) },
            onSeek = { target ->
                previewPositionState.value = target.coerceIn(0, previewDurationMs.coerceAtLeast(0))
                runCatching { playerConnection.seekTo(previewPositionState.value) }
            },
            onCyclePlaybackMode = cyclePlaybackMode,
            onToggleTranslation = { showTranslatedPreviewLyric = !showTranslatedPreviewLyric },
            onLocateTrack = {
                val mode = when {
                    activeSong.platform == "local" -> "local"
                    previewCurrentPlaylistId != null && likedPlaylist?.id == previewCurrentPlaylistId -> "liked"
                    previewCurrentPlaylistId != null -> "playlist"
                    else -> "search"
                }
                val trackId = if (activeSong.platform == "local") {
                    activeSong.id
                } else {
                    previewCurrentTrack?.id?.toString().orEmpty()
                }
                activity.requestTrackLocation(
                    mode = mode,
                    trackId = trackId,
                    playlistId = previewCurrentPlaylistId ?: 0L,
                    title = activeSong.title,
                    artist = activeSong.artist,
                )
                status = "正在定位当前播放歌曲：" + activeSong.title
            },
        )
    }

    if (showLocalTagConfirmation) {
        LocalTagBatchConfirmationDialog(
            targetFolder = localMusicFolderUri?.let { uri ->
                runCatching { DocumentFile.fromTreeUri(context, uri)?.name }.getOrNull()
            } ?: "设备音乐媒体库（MediaStore）",
            tracks = selectedLocalBatchTracks,
            onConfirm = {
                showLocalTagConfirmation = false
                beginLocalTagBatchAfterConsent()
            },
            onDismiss = { showLocalTagConfirmation = false },
        )
    }

    if (showDownloadBatchResults) {
        DownloadBatchResultsDialog(
            state = downloadBatchState,
            onDismiss = {
                showDownloadBatchResults = false
                clearBatchSelection()
            },
            onCancel = stopSelectedBatch,
        )
    }

    if (showLocalTagResults) {
        LocalTagBatchResultsDialog(
            results = localTagResults,
            isRunning = localTagBatchRunning,
            completed = localTagBatchCompleted,
            total = localTagBatchTotal,
            onDismiss = {
                showLocalTagResults = false
                localTagResults = emptyList()
                localTagBatchTotal = 0
                localTagBatchCompleted = 0
                clearBatchSelection()
            },
            onCancel = { localTagJob?.cancel() },
        )
    }

    if (showDownloadSettings) {
        DownloadSettingsDialog(
            sourceProvider = sourceProvider,
            flacPlatform = flacPlatform,
            selectedQuality = selectedQuality,
            floatingLyricsExpandedByDefault = floatingLyricsExpandedByDefault,
            floatingLyricsTranslatedByDefault = floatingLyricsTranslatedByDefault,
            floatingLyricsFontSizeSp = floatingLyricsFontSizeSp,
            localMusicFolderName = localMusicFolderUri?.let {
                runCatching { DocumentFile.fromTreeUri(context, it)?.name }.getOrNull()
            } ?: "默认：下载/-07-MusicMeta 与 Music",
            isScanningLocalMusic = isScanningLocalMusic,
            destinationFolderName = destinationFolderName,
            namingFormat = namingFormat,
            folderRule = folderRule,
            downloadLyrics = downloadLyrics,
            writeAudioTags = writeAudioTags,
            saveTranslatedLyrics = saveTranslatedLyrics,
            saveRomanizationLyrics = saveRomanizationLyrics,
            saveWordByWordLyrics = saveWordByWordLyrics,
            busy = busy,
            onDismissRequest = { showDownloadSettings = false },
            onSourceProviderChange = selectSourceProvider,
            onSourcePlatformChange = persistSourcePlatform,
            onQualityChange = setQuality,
            onFloatingLyricsExpandedChange = { value ->
                floatingLyricsExpandedByDefault = value
                showPreviewDetails = value
                folderPreferences.edit()
                    .putBoolean("floating_lyrics_expanded_by_default", value)
                    .apply()
            },
            onFloatingLyricsTranslatedChange = { value ->
                floatingLyricsTranslatedByDefault = value
                showTranslatedPreviewLyric = value
                folderPreferences.edit()
                    .putBoolean("floating_lyrics_translated_by_default", value)
                    .apply()
            },
            onFloatingLyricsFontSizeChange = { size ->
                floatingLyricsFontSizeSp = size
                folderPreferences.edit().putFloat("floating_lyrics_font_size_sp", size).apply()
            },
            onChooseLocalMusicFolder = { localFolderPicker.launch(localMusicFolderUri) },
            onScanLocalMusic = scanLocalMusic,
            onChooseDownloadFolder = { destinationPicker.launch(destinationTreeUri) },
            onNamingFormatChange = { value ->
                namingFormat = value
                folderPreferences.edit().putString("naming_format", value).apply()
            },
            onOpenClearCacheConfirm = { showClearCacheConfirm = true },
            onFolderRuleChange = { value ->
                folderRule = value
                folderPreferences.edit().putString("folder_rule", value).apply()
            },
            onDownloadLyricsChange = { value ->
                downloadLyrics = value
                folderPreferences.edit().putBoolean("download_lyrics", value).apply()
            },
            onWriteAudioTagsChange = { value ->
                writeAudioTags = value
                folderPreferences.edit().putBoolean("write_audio_tags", value).apply()
            },
            onSaveTranslatedLyricsChange = { value ->
                saveTranslatedLyrics = value
                folderPreferences.edit().putBoolean("save_translated_lyrics", value).apply()
            },
            onSaveRomanizationLyricsChange = { value ->
                saveRomanizationLyrics = value
                folderPreferences.edit().putBoolean("save_romanization_lyrics", value).apply()
            },
            onSaveWordByWordLyricsChange = { value ->
                saveWordByWordLyrics = value
                folderPreferences.edit().putBoolean("save_word_by_word_lyrics", value).apply()
            },
        )
    }

    if (showInteractionHelp) {
        InteractionHelpDialog(
            onDismissRequest = { showInteractionHelp = false },
        )
    }

    if (showClearCacheConfirm) {
        ClearCacheConfirmationDialog(
            onDismissRequest = { showClearCacheConfirm = false },
            onConfirm = {
                showClearCacheConfirm = false
                scope.launch {
                    val clearedBytes = withContext(Dispatchers.IO) {
                        MusicMetaPersistence.clearTemporaryCache(context)
                    }
                    status = "临时缓存已清理，释放约 " + (clearedBytes / 1024) + " KB。"
                }
            },
        )
    }

    if (verificationOpen) {
        LaunchedEffect(verificationOpen, verificationCookiePollRequest, verificationPageLoaded) {
            if (!verificationOpen || !verificationPageLoaded) return@LaunchedEffect
            val cookie = readFlacSiteCookieHeader()
            if (hasRequiredFlacSiteCookies(cookie)) {
                verificationCookieStatus = flacSiteCookieStatus(cookie)
                verificationOpen = false
                status = "下载站会话 Cookie 已就绪；请重新搜索。"
            } else {
                verificationCookieStatus =
                    "当前没有可用的下载站 Cookie。无需等待或完成 Cookie 获取；应用会直接请求接口，是否可用由接口响应决定。"
            }
        }
        DownloadSiteSessionDialog(
            homeUrl = FLAC_SITE_HOME,
            verificationCookieStatus = verificationCookieStatus,
            onDismissRequest = { verificationOpen = false },
            onRetryCookieCheck = { verificationCookiePollRequest += 1 },
            onPageStarted = { verificationPageLoaded = false },
            onPageFinished = {
                verificationPageLoaded = true
                verificationCookieStatus = flacSiteCookieStatus(readFlacSiteCookieHeader())
            },
            onWebsiteDownload = { url, userAgent, disposition, mimeType, referer ->
                latestWebsiteDownload(
                    url,
                    userAgent,
                    disposition,
                    mimeType,
                    referer,
                    readFlacSiteCookieHeader(referer),
                )
            },
        )
    }
}


@Composable
private fun ManualSourceSearchPanel(
    title: String,
    isSearching: Boolean,
    results: List<FlacSiteSong>,
    platform: String,
    backend: String,
    quality: String,
    isResolvingUrl: Boolean,
    isDownloading: Boolean,
    activeDownloadSourceKey: String?,
    onPlatformChange: (String) -> Unit,
    onQualityChange: (String) -> Unit,
    onDownload: (FlacSiteSong) -> Unit,
    onPlay: (FlacSiteSong) -> Unit,
    onCopy: (FlacSiteSong) -> Unit,
    coverResolver: suspend (FlacSiteSong) -> String,
    previewingSourceKey: String?,
    isPreviewPlaying: Boolean,
    isPreviewLoading: Boolean,
    selectionMode: Boolean = false,
    selectedSourceKeys: Set<String> = emptySet(),
    onEnterSelection: (FlacSiteSong) -> Unit = {},
    onToggleSelection: (FlacSiteSong) -> Unit = {},
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceColor),
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("搜索结果", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(title, color = SubInk, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    MusicSourceConfig.platformsFor(backend).forEach { option ->
                        FilterChip(
                            selected = platform == option.id,
                            onClick = { onPlatformChange(option.id) },
                            label = { Text(option.label, fontSize = 10.sp) },
                            enabled = !isSearching && !isResolvingUrl && !isDownloading,
                        )
                    }
                }
            }
            if (isSearching) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Accent, strokeWidth = 2.dp)
                    Spacer(Modifier.size(8.dp))
                    Text("正在搜索音源…", color = SubInk, fontSize = 12.sp)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text("音质", color = SubInk, fontSize = 11.sp)
                    FilterChip(
                        selected = quality == "128k",
                        onClick = { onQualityChange("128k") },
                        enabled = !isResolvingUrl && !isDownloading,
                        label = { Text("128k", fontSize = 10.sp) },
                    )
                    FilterChip(
                        selected = quality == "320k",
                        onClick = { onQualityChange("320k") },
                        enabled = !isResolvingUrl && !isDownloading,
                        label = { Text("320k", fontSize = 10.sp) },
                    )
                    FilterChip(
                        selected = quality == "FLAC",
                        onClick = { onQualityChange("FLAC") },
                        enabled = !isResolvingUrl && !isDownloading,
                        label = { Text("FLAC", fontSize = 10.sp) },
                    )
                }
                if (results.isEmpty()) {
                    Text("没有找到匹配音源，切换平台或修改关键词再试。", color = SubInk, fontSize = 12.sp)
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        results.forEach { song ->
                            val isActiveDownload = activeDownloadSourceKey == sourceSelectionKey(song) && (isResolvingUrl || isDownloading)
                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
                                    .background(PageBackground).padding(9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (selectionMode) {
                                    Checkbox(
                                        checked = sourceSelectionKey(song) in selectedSourceKeys,
                                        onCheckedChange = { onToggleSelection(song) },
                                    )
                                }
                                SourceCoverImage(
                                    song = song,
                                    size = 42.dp,
                                    coverResolver = coverResolver,
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(song.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        listOf(song.artist, song.album).filter { it.isNotBlank() }.joinToString(" · "),
                                        color = SubInk, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    )
                                    if (song.platform.startsWith("gd:")) {
                                        Text("GD Studio · " + MusicSourceConfig.labelForPlatform(song.platform.removePrefix("gd:")), color = Accent, fontSize = 9.sp)
                                    }
                                }
                                if (!selectionMode) {
                                    IconButton(
                                        onClick = { onPlay(song) },
                                        enabled = !isPreviewLoading && !isResolvingUrl && !isDownloading,
                                        modifier = Modifier.size(30.dp).semantics { contentDescription = "播放音源" },
                                    ) {
                                        PlayGlyph(
                                            isPlaying = previewingSourceKey == song.platform + ":" + song.id && isPreviewPlaying,
                                            isLoading = previewingSourceKey == song.platform + ":" + song.id && isPreviewLoading,
                                        )
                                    }
                                    IconButton(
                                        onClick = { onCopy(song) },
                                        modifier = Modifier.size(28.dp).semantics {
                                            contentDescription = "复制歌曲名和艺人"
                                        },
                                    ) { CopyGlyph() }
                                    Box(
                                        modifier = Modifier.clip(RoundedCornerShape(11.dp)).background(SoftAccent)
                                            .pointerInput(song.id, song.platform, selectionMode, isResolvingUrl, isDownloading) {
                                                detectTapGestures(
                                                    onTap = { if (selectionMode) onToggleSelection(song) else if (!isResolvingUrl && !isDownloading) onDownload(song) },
                                                    onLongPress = { if (!selectionMode) onEnterSelection(song) },
                                                )
                                            }
                                            .semantics { contentDescription = "下载音源；长按加入多选" }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (isActiveDownload) CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp, color = Accent)
                                        else Text("下载", fontSize = 11.sp, color = Accent, fontWeight = FontWeight.SemiBold)
                                    }
                                }               }
                            }
                        }
                    }
                }
            }
        }
    }

@Composable
internal fun SourceCoverImage(
    song: FlacSiteSong,
    size: Dp,
    coverResolver: suspend (FlacSiteSong) -> String,
    resolveMissingCover: Boolean = false,
) {
    var resolvedCoverUrl by remember(song.platform, song.id, song.coverUrl) {
        mutableStateOf(song.coverUrl)
    }
    LaunchedEffect(song.platform, song.id, song.coverUrl, resolveMissingCover) {
        // GD Studio's search returns pic_id rather than a direct image URL. Resolving every row
        // issues one additional API call per candidate and quickly exhausts its five-minute quota.
        // Keep a placeholder in result lists; playback resolves artwork for the selected song.
        if (resolveMissingCover && resolvedCoverUrl.isBlank()) {
            resolvedCoverUrl = runCatching { coverResolver(song) }.getOrDefault("")
        }
    }
    AsyncImage(
        model = resolvedCoverUrl.takeIf { it.isNotBlank() },
        contentDescription = "音源封面",
        placeholder = painterResource(id = R.drawable.musicmeta_cover),
        error = painterResource(id = R.drawable.musicmeta_cover),
        modifier = Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(SoftAccent),
        contentScale = ContentScale.Crop,
    )
}

@Composable
internal fun PlayGlyph(isPlaying: Boolean, isLoading: Boolean) {
    if (isLoading) {
        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = SubInk, strokeWidth = 1.6.dp)
    } else {
        Icon(
            painter = painterResource(if (isPlaying) R.drawable.lucide_pause else R.drawable.lucide_play),
            contentDescription = null,
            tint = Accent,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun ErrorGlyph(enabled: Boolean) {
    Icon(
        painter = painterResource(R.drawable.lucide_circle_alert),
        contentDescription = null,
        tint = if (enabled) Accent else SubInk,
        modifier = Modifier.size(22.dp),
    )
}


@Composable
internal fun EnterGlyph() {
    Icon(painterResource(R.drawable.lucide_log_in), null, tint = Accent, modifier = Modifier.size(20.dp))
}

@Composable
internal fun PageArrowGlyph(pointsLeft: Boolean, tint: Color) {
    Icon(
        painterResource(if (pointsLeft) R.drawable.lucide_chevron_left else R.drawable.lucide_chevron_right),
        null,
        tint = tint,
        modifier = Modifier.size(22.dp),
    )
}

@Composable
internal fun FloatingWindowGlyph(enabled: Boolean) {
    Icon(painterResource(R.drawable.lucide_picture_in_picture_2), null,
        tint = if (enabled) Accent else SubInk, modifier = Modifier.size(22.dp))
}

@Composable
internal fun SettingsGlyph() {
    Icon(painterResource(R.drawable.lucide_settings), null, tint = Accent, modifier = Modifier.size(22.dp))
}

@Composable
internal fun WebpageGlyph() {
    Icon(painterResource(R.drawable.lucide_globe), null, tint = Accent, modifier = Modifier.size(22.dp))
}

@Composable
internal fun CopyGlyph(enabled: Boolean = true) {
    Icon(painterResource(R.drawable.lucide_copy), null,
        tint = if (enabled) Accent else SubInk, modifier = Modifier.size(19.dp))
}

@Composable
internal fun ErrorReportGlyph(enabled: Boolean = true) {
    Icon(painterResource(R.drawable.lucide_circle_alert), null,
        tint = if (enabled) Accent else SubInk, modifier = Modifier.size(19.dp))
}

@Composable
internal fun HomeGlyph() {
    Icon(painterResource(R.drawable.lucide_house), null, tint = Accent, modifier = Modifier.size(23.dp))
}



private fun previewSourceLabel(song: FlacSiteSong): String = when {
    song.platform == "local" -> "本地文件"
    song.platform.startsWith("gd:") -> "GD Studio · " + song.platform.removePrefix("gd:")
    else -> MusicSourceConfig.labelForPlatform(song.platform)
}

private fun metadataTrackForSource(song: FlacSiteSong): MusicTrack {
    // Only a native NetEase ID is safe to pass to NetEase-specific metadata APIs.
    val neteaseId = if (song.platform == "wyy" || song.platform == "netease") {
        song.id.toLongOrNull()?.takeIf { it > 0L } ?: 0L
    } else 0L
    return MusicTrack(
        id = neteaseId,
        title = song.title,
        artists = song.artist,
        album = song.album,
        coverUrl = song.coverUrl,
    )
}

internal fun loadSavedDestination(context: Context): Uri? {
    val preferences = context.getSharedPreferences("music_meta_settings", Context.MODE_PRIVATE)
    val raw = preferences.getString("destination_tree_uri", null) ?: return null
    val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
    val permissionIsPersisted = context.contentResolver.persistedUriPermissions.any {
        it.uri == uri && it.isReadPermission && it.isWritePermission
    }
    if (!permissionIsPersisted) {
        preferences.edit().remove("destination_tree_uri").apply()
        return null
    }
    return uri
}


private fun readFlacSiteCookieHeader(url: String = FLAC_SITE_HOME): String? {
    val manager = CookieManager.getInstance()
    manager.flush()
    return manager.getCookie(url)
}

private fun flacSiteCookieStatus(cookie: String?): String =
    if (hasRequiredFlacSiteCookies(cookie)) {
        "Cookie 已就绪：sl-session 和 sl_jwt_session 均存在。"
    } else {
        "当前页面没有提供可选的 SafeLine 会话 Cookie；接口仍会先尝试直接请求。"
    }

private const val fallbackUserAgent = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36"
