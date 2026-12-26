package com.wulinlee.musicmeta

import android.content.Context
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.activity.compose.setContent
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wulinlee.musicmeta.ui.theme.MusicMetaTheme
import com.wulinlee.musicmeta.ui.navigation.MusicMetaNavigation
import kotlin.math.pow
import kotlin.math.ln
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

internal data class OverlayOpenRequest(
    val requestId: Long,
    val mode: String,
    val trackId: String,
    val playlistId: Long,
    val playlistPosition: Int?,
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
            playlistPosition = intent.getIntExtra(FloatingMiniPlayerService.EXTRA_OPEN_PLAYLIST_POSITION, -1)
                .takeIf { it >= 0 },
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
        playlistPosition: Int? = null,
    ) {
        pendingOverlayOpenRequest = OverlayOpenRequest(
            requestId = ++overlayOpenRequestSequence,
            mode = mode,
            trackId = trackId,
            playlistId = playlistId,
            playlistPosition = playlistPosition,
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
                taskStore = SqliteDownloadTaskStore(applicationContext),
                downloadScheduler = WorkManagerDownloadScheduler(applicationContext),
            ),
        ).get(DownloadViewModel::class.java)
        setContent {
            MusicMetaTheme {
                MusicMetaNavigation(
                    localMusicViewModel = localMusicViewModel,
                    playlistViewModel = playlistViewModel,
                    musicSearchViewModel = musicSearchViewModel,
                    downloadViewModel = downloadViewModel,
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
