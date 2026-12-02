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
import android.media.AudioAttributes
import android.provider.MediaStore
import android.os.Bundle
import android.os.Build
import android.widget.Toast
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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wulinlee.musicmeta.ui.theme.MusicMetaTheme
import com.wulinlee.musicmeta.ui.navigation.MusicMetaNavigation
import com.wulinlee.musicmeta.ui.screens.local.localMusicContent
import com.wulinlee.musicmeta.ui.screens.playlist.InlineSourceResultsContent
import com.wulinlee.musicmeta.ui.screens.playlist.playlistInputSections
import com.wulinlee.musicmeta.ui.components.MainScreenBottomBar
import com.wulinlee.musicmeta.ui.components.MainScreenTopBar
import com.wulinlee.musicmeta.ui.components.ClearCacheConfirmationDialog
import com.wulinlee.musicmeta.ui.components.DownloadSettingsDialog
import com.wulinlee.musicmeta.ui.components.DownloadSiteSessionDialog
import com.wulinlee.musicmeta.ui.components.InteractionHelpDialog
import com.wulinlee.musicmeta.ui.screens.playlist.playlistEmptyStateContent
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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException
import kotlin.math.pow
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.ceil

internal const val PREVIOUS_DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP = 15.04f
internal const val DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP = 17.28f
internal const val MIN_FLOATING_LYRICS_FONT_SIZE_SP = DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP / 2f
internal const val MAX_FLOATING_LYRICS_FONT_SIZE_SP = DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP * 2f
internal const val FLOATING_LYRICS_PANEL_HEIGHT_DP = 70
internal const val FLOATING_LYRICS_PANEL_VERTICAL_PADDING_DP = 2
internal const val FLOATING_LYRICS_PROGRESS_HEIGHT_DP = 18

/**
 * Keep the default lyric card compact. Increase its height only when the selected font
 * needs more room for two lines, while leaving the progress area independent.
 */
internal fun floatingLyricsPanelHeightDp(
    fontSizeSp: Float = DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP,
): Int {
    val safeFontSize = fontSizeSp.coerceIn(
        MIN_FLOATING_LYRICS_FONT_SIZE_SP,
        MAX_FLOATING_LYRICS_FONT_SIZE_SP,
    )
    val requiredTextHeightDp = safeFontSize * 1.12f * 2f
    val requiredPanelHeightDp = ceil(
        requiredTextHeightDp +
            2 * FLOATING_LYRICS_PANEL_VERTICAL_PADDING_DP +
            FLOATING_LYRICS_PROGRESS_HEIGHT_DP,
    ).toInt()
    return maxOf(FLOATING_LYRICS_PANEL_HEIGHT_DP, requiredPanelHeightDp)
}

internal fun floatingLyricsTextAreaHeightDp(
    fontSizeSp: Float = DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP,
): Float =
    floatingLyricsPanelHeightDp(fontSizeSp) -
        2 * FLOATING_LYRICS_PANEL_VERTICAL_PADDING_DP -
        FLOATING_LYRICS_PROGRESS_HEIGHT_DP.toFloat()

internal fun floatingLyricsFontSizeAfterDefaultMigration(
    storedSize: Float?,
    migrationComplete: Boolean,
): Float {
    val shouldAdoptLargerDefault = !migrationComplete &&
        (storedSize == null || storedSize == PREVIOUS_DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP)
    return (if (shouldAdoptLargerDefault) DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP
    else storedSize ?: DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP)
        .coerceIn(MIN_FLOATING_LYRICS_FONT_SIZE_SP, MAX_FLOATING_LYRICS_FONT_SIZE_SP)
}

internal fun localTrackIndexForOverlayUri(
    orderedTrackUris: List<String>,
    targetUri: String,
): Int = orderedTrackUris.indexOfFirst { it == targetUri }

internal fun floatingLyricsFontSizeFromSlider(progress: Float): Float =
    (DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP * 4.0.pow(progress.coerceIn(0f, 1f).toDouble() - 0.5)).toFloat()
        .coerceIn(MIN_FLOATING_LYRICS_FONT_SIZE_SP, MAX_FLOATING_LYRICS_FONT_SIZE_SP)

internal fun floatingLyricsFontSliderPosition(sizeSp: Float): Float =
    (0.5 + ln(
        sizeSp.coerceIn(MIN_FLOATING_LYRICS_FONT_SIZE_SP, MAX_FLOATING_LYRICS_FONT_SIZE_SP).toDouble() /
            DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP.toDouble(),
    ) / ln(4.0)).toFloat().coerceIn(0f, 1f)

private const val FLAC_SITE_HOME = "https://flac.music.hi.cn/"

internal data class OverlayOpenRequest(
    val requestId: Long,
    val mode: String,
    val trackId: String,
    val playlistId: Long,
    val title: String,
    val artist: String,
)

// Activity shell: owns platform lifecycle and creates the Activity-scoped dependencies.
// The complete visible screen is hosted by the main Navigation Compose destination.
class MainActivity : ComponentActivity() {
    internal var pendingOverlayOpenRequest by mutableStateOf<OverlayOpenRequest?>(null)
        private set
    private var overlayOpenRequestSequence = 0L

    private fun acceptOverlayOpenIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(FloatingMiniPlayerService.EXTRA_OPEN_APP_AND_LOCATE, false) != true) return
        pendingOverlayOpenRequest = OverlayOpenRequest(
            requestId = ++overlayOpenRequestSequence,
            mode = intent.getStringExtra(FloatingMiniPlayerService.EXTRA_OPEN_MODE).orEmpty(),
            trackId = intent.getStringExtra(FloatingMiniPlayerService.EXTRA_OPEN_TRACK_ID).orEmpty(),
            playlistId = intent.getLongExtra(FloatingMiniPlayerService.EXTRA_OPEN_PLAYLIST_ID, 0L),
            title = intent.getStringExtra(FloatingMiniPlayerService.EXTRA_TITLE).orEmpty(),
            artist = intent.getStringExtra(FloatingMiniPlayerService.EXTRA_ARTIST).orEmpty(),
        )
    }

    internal fun clearOverlayOpenRequest(requestId: Long) {
        if (pendingOverlayOpenRequest?.requestId == requestId) pendingOverlayOpenRequest = null
    }

    internal fun requestTrackLocation(
        mode: String,
        trackId: String,
        playlistId: Long,
        title: String,
        artist: String,
    ) {
        pendingOverlayOpenRequest = OverlayOpenRequest(
            requestId = ++overlayOpenRequestSequence,
            mode = mode,
            trackId = trackId,
            playlistId = playlistId,
            title = title,
            artist = artist,
        )
    }

    private val floatingOverlayReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val command = intent?.getStringExtra(FloatingMiniPlayerService.EXTRA_COMMAND) ?: return
            val position = intent.getIntExtra(FloatingMiniPlayerService.EXTRA_POSITION_MS, 0)
            FloatingMiniPlayerBridge.onCommand?.invoke(command, position)
        }
    }
    private var floatingOverlayReceiverRegistered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        acceptOverlayOpenIntent(intent)
        ContextCompat.registerReceiver(this, floatingOverlayReceiver, IntentFilter(FloatingMiniPlayerService.ACTION_CONTROL), ContextCompat.RECEIVER_NOT_EXPORTED)
        floatingOverlayReceiverRegistered = true
        val playlistPreferences = getSharedPreferences("music_meta_settings", Context.MODE_PRIVATE)
        val musicSearchViewModel = ViewModelProvider(
            this,
            MusicSearchViewModelFactory(MusicSearchRepository(FlacMusicProvider())),
        ).get(MusicSearchViewModel::class.java)
        val playlistViewModel = ViewModelProvider(
            this,
            PlaylistViewModelFactory(
                PlaylistRepository(PublicPlaylistProvider()),
                SharedPreferencesPlaylistCacheDataSource(playlistPreferences),
            ),
        ).get(PlaylistViewModel::class.java)
        val localMusicViewModel = ViewModelProvider(
            this,
            LocalMusicViewModelFactory(
                LocalMusicRepository(AndroidLocalMusicDataSource(applicationContext)),
            ),
        ).get(LocalMusicViewModel::class.java)
        val downloadProvider = FlacMusicProvider()
        val previewPlayerFactory = AndroidPreviewPlayerFactory()
        val downloadViewModel = ViewModelProvider(
            this,
            DownloadViewModelFactory(
                workflow = DownloadCoordinator(
                    dataSource = AndroidDownloadWorkflowDataSource(applicationContext),
                    metadataRepository = DownloadMetadataRepository(
                        trackAssetsDataSource = MetadataProvider(),
                        sourceLyricsDataSource = downloadProvider,
                    ),
                ),
                downloadUrlRepository = DownloadUrlRepository(downloadProvider),
            ),
        ).get(DownloadViewModel::class.java)
        setContent {
            MusicMetaTheme {
                MusicMetaNavigation(
                    localMusicViewModel = localMusicViewModel,
                    playlistViewModel = playlistViewModel,
                    musicSearchViewModel = musicSearchViewModel,
                    downloadViewModel = downloadViewModel,
                    previewPlayerFactory = previewPlayerFactory,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        acceptOverlayOpenIntent(intent)
    }

    override fun onDestroy() {
        if (floatingOverlayReceiverRegistered) {
            runCatching { unregisterReceiver(floatingOverlayReceiver) }
            floatingOverlayReceiverRegistered = false
        }
        super.onDestroy()
    }
}
