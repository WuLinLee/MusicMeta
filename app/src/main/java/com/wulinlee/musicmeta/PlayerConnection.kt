@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.wulinlee.musicmeta

import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import java.util.concurrent.ExecutionException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal fun musicMetaRepeatMode(mode: Int): Int =
    if (mode == 2) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF

internal fun musicMetaShuffleModeEnabled(mode: Int): Boolean = mode == 1

internal fun sessionCommandResultFailureMessage(resultCode: Int): String = when (resultCode) {
    SessionResult.RESULT_ERROR_BAD_VALUE ->
        "播放服务拒绝了播放请求：媒体地址或播放队列参数无效（BAD_VALUE，$resultCode）。"
    SessionResult.RESULT_ERROR_PERMISSION_DENIED ->
        "播放服务拒绝了播放请求：应用没有播放队列操作权限（PERMISSION_DENIED，$resultCode）。"
    SessionResult.RESULT_ERROR_NOT_SUPPORTED ->
        "播放服务不支持这项播放请求（NOT_SUPPORTED，$resultCode）。"
    else -> "播放服务没有接受这次播放请求（结果码 $resultCode）。"
}

internal fun shouldRestorePlaybackUi(snapshot: PlayerConnectionSnapshot): Boolean =
    snapshot.isConnected &&
        !snapshot.mediaId.isNullOrBlank() &&
        snapshot.platform.isNotBlank() &&
        snapshot.playbackState != Player.STATE_IDLE

/**
 * A service-owned queue transition (notably local shuffle) may change the current Media3
 * item while the UI still marks the previous item as loading. Let the service snapshot
 * become authoritative unless an app-originated play request is still pending.
 */
internal fun shouldAdoptServicePlaybackUi(
    snapshot: PlayerConnectionSnapshot,
    activeMediaId: String?,
    pendingRequestMediaId: String?,
): Boolean =
    shouldRestorePlaybackUi(snapshot) &&
        snapshot.mediaId != activeMediaId &&
        pendingRequestMediaId == null

internal data class PlayerConnectionSnapshot(
    val isConnected: Boolean = false,
    val mediaId: String? = null,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val coverUrl: String = "",
    val sourceKey: String? = null,
    val platform: String = "",
    val playlistMode: String? = null,
    val playlistId: Long? = null,
    val trackId: Long? = null,
    val playlistPosition: Int? = null,
    val playbackState: Int = Player.STATE_IDLE,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val playbackMode: Int = PLAYBACK_MODE_SEQUENTIAL,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val failureEventId: Long = 0L,
    val failureKind: String? = null,
    val failureSummary: String? = null,
    val failureSourceKey: String? = null,
    val retryRecommended: Boolean = false,
    val playbackError: String? = null,
    val connectionError: String? = null,
    val navigationEventId: Long = 0L,
    val navigationFailureKind: String? = null,
    val navigationFailureSummary: String? = null,
)

internal fun shouldFinishLocalPlaybackLoading(
    snapshot: PlayerConnectionSnapshot,
    activeMediaId: String,
): Boolean {
    if (activeMediaId.isBlank() ||
        (snapshot.mediaId != activeMediaId && snapshot.failureSourceKey != activeMediaId)
    ) return false
    return snapshot.isPlaying ||
        snapshot.playbackState == Player.STATE_READY ||
        snapshot.playbackState == Player.STATE_ENDED ||
        !snapshot.playbackError.isNullOrBlank() ||
        !snapshot.failureKind.isNullOrBlank() ||
        !snapshot.connectionError.isNullOrBlank()
}

internal fun shouldUseQueuedNext(
    mediaItemCount: Int,
    currentIndex: Int,
    shuffleEnabled: Boolean,
): Boolean =
    mediaItemCount > 1 &&
        currentIndex in 0 until mediaItemCount &&
        (shuffleEnabled || currentIndex + 1 < mediaItemCount)

internal fun shouldUseQueuedPrevious(
    mediaItemCount: Int,
    currentIndex: Int,
    shuffleEnabled: Boolean,
): Boolean =
    mediaItemCount > 1 &&
        currentIndex in 0 until mediaItemCount &&
        (shuffleEnabled || currentIndex > 0)

/**
 * The only app-side connection to MusicMetaPlaybackService.
 *
 * The service owns ExoPlayer and its playback clock. This class owns only the MediaController
 * connection and publishes a read-only snapshot for Compose and the floating-player bridge.
 * It never resolves a Provider URL and never changes the selected source or platform.
 */
internal class PlayerConnection(context: Context) {
    private val appContext = context.applicationContext
    private val mainExecutor = ContextCompat.getMainExecutor(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _controller = MutableStateFlow<MediaController?>(null)
    val controller: StateFlow<MediaController?> = _controller.asStateFlow()

    private val _snapshot = MutableStateFlow(PlayerConnectionSnapshot())
    val snapshot: StateFlow<PlayerConnectionSnapshot> = _snapshot.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var reconnectJob: Job? = null
    private var positionTicker: Job? = null
    private var navigationHandler: ((Int, Boolean) -> Unit)? = null
    private var released = false

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publishSnapshot(_controller.value)
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            _snapshot.value = _snapshot.value.copy(
                isPlaying = false,
                isLoading = false,
                playbackState = Player.STATE_IDLE,
                playbackError = error.message?.takeIf(String::isNotBlank)
                    ?: "Media3 播放失败（错误码 ${error.errorCode}）。",
            )
        }
    }

    private val controllerListener = object : MediaController.Listener {
        override fun onCustomCommand(
            controller: MediaController,
            command: SessionCommand,
            args: Bundle,
        ): ListenableFuture<androidx.media3.session.SessionResult> {
            val direction = when (command.customAction) {
                MusicMetaPlaybackService.CUSTOM_ACTION_REQUEST_PREVIOUS -> -1
                MusicMetaPlaybackService.CUSTOM_ACTION_REQUEST_NEXT -> 1
                else -> null
            }
            if (direction != null) {
                navigationHandler?.invoke(
                    direction,
                    args.getBoolean(MusicMetaPlaybackService.EXTRA_AUTOMATIC_ADVANCE, false),
                )
                return Futures.immediateFuture(
                    androidx.media3.session.SessionResult(androidx.media3.session.SessionResult.RESULT_SUCCESS),
                )
            }
            return Futures.immediateFuture(
                androidx.media3.session.SessionResult(androidx.media3.session.SessionResult.RESULT_ERROR_NOT_SUPPORTED),
            )
        }

        override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
            val navigationEvent = extras.getLong(
                MusicMetaPlaybackService.EXTRA_NAVIGATION_EVENT_ID,
                0L,
            )
            if (navigationEvent > _snapshot.value.navigationEventId) {
                _snapshot.value = _snapshot.value.copy(
                    navigationEventId = navigationEvent,
                    navigationFailureKind = extras.getString(
                        MusicMetaPlaybackService.EXTRA_NAVIGATION_FAILURE_KIND,
                    ),
                    navigationFailureSummary = extras.getString(
                        MusicMetaPlaybackService.EXTRA_NAVIGATION_FAILURE_SUMMARY,
                    ),
                )
            }
            val kind = extras.getString(MusicMetaPlaybackService.EXTRA_PLAYBACK_FAILURE_KIND)
            val current = _snapshot.value
            if (kind.isNullOrBlank()) {
                _snapshot.value = current.copy(
                    failureKind = null,
                    failureSummary = null,
                    failureSourceKey = null,
                    retryRecommended = false,
                    playbackError = null,
                )
                return
            }
            val summary = extras.getString(MusicMetaPlaybackService.EXTRA_PLAYBACK_FAILURE_SUMMARY)
            _snapshot.value = current.copy(
                failureEventId = current.failureEventId + 1L,
                failureKind = kind,
                failureSummary = summary,
                failureSourceKey = extras.getString(MusicMetaPlaybackService.EXTRA_PLAYBACK_SOURCE_KEY),
                retryRecommended = extras.getBoolean(MusicMetaPlaybackService.EXTRA_PLAYBACK_RETRY_RECOMMENDED),
                playbackError = summary?.takeIf(String::isNotBlank) ?: "播放服务报告了媒体读取错误。",
            )
        }

        override fun onDisconnected(controller: MediaController) {
            if (_controller.value !== controller) return
            positionTicker?.cancel()
            positionTicker = null
            _controller.value = null
            controllerFuture = null
            _snapshot.value = _snapshot.value.copy(
                isConnected = false,
                isPlaying = false,
                isLoading = false,
                playbackState = Player.STATE_IDLE,
            )
            if (!released) {
                reconnectJob?.cancel()
                reconnectJob = scope.launch {
                    delay(RECONNECT_DELAY_MS)
                    connect()
                }
            }
        }
    }

    fun connect() {
        if (released || _controller.value != null || controllerFuture != null) return
        val future = MediaController.Builder(
            appContext,
            MusicMetaPlaybackService.sessionToken(appContext),
        )
            .setListener(controllerListener)
            .buildAsync()
        controllerFuture = future
        future.addListener({
            if (released || controllerFuture !== future) {
                MediaController.releaseFuture(future)
                return@addListener
            }
            try {
                val connected = future.get()
                controllerFuture = future
                connected.addListener(playerListener)
                _controller.value = connected
                publishSnapshot(connected)
            } catch (error: Exception) {
                controllerFuture = null
                val cause = (error as? ExecutionException)?.cause ?: error
                _snapshot.value = _snapshot.value.copy(
                    isConnected = false,
                    connectionError = cause.message?.takeIf(String::isNotBlank) ?: "无法连接播放服务",
                )
                reconnectJob?.cancel()
                reconnectJob = scope.launch {
                    delay(RECONNECT_DELAY_MS)
                    connect()
                }
            }
        }, mainExecutor)
    }

    suspend fun awaitController(timeoutMs: Long = DEFAULT_CONNECT_TIMEOUT_MS): MediaController =
        withTimeout(timeoutMs) { controller.filterNotNull().first() }

    fun isCurrent(mediaId: String): Boolean =
        _controller.value?.currentMediaItem?.mediaId == mediaId

    fun setNavigationHandler(handler: ((Int, Boolean) -> Unit)?) {
        navigationHandler = handler
    }

    fun playQueue(
        items: List<Media3PlaybackItem>,
        startIndex: Int = 0,
        navigationContext: PlaybackNavigationContext? = null,
    ): Boolean {
        val connected = _controller.value ?: return false
        if (items.isEmpty()) return false
        val command = SessionCommand(MusicMetaPlaybackService.CUSTOM_ACTION_PLAY_QUEUE, Bundle.EMPTY)
        if (!connected.isSessionCommandAvailable(command)) return false
        val future = connected.sendCustomCommand(
            command,
            MusicMetaPlaybackService.playQueueArgs(items, startIndex, navigationContext),
        )
        future.addListener({
            runCatching {
                val result = future.get()
                if (result.resultCode != androidx.media3.session.SessionResult.RESULT_SUCCESS) {
                    _snapshot.value = _snapshot.value.copy(
                        connectionError = "播放服务未接受这次播放请求（${result.resultCode}）",
                    )
                }
            }.onFailure { error ->
                _snapshot.value = _snapshot.value.copy(
                    connectionError = error.message?.takeIf(String::isNotBlank) ?: "发送播放请求失败",
                )
            }
        }, mainExecutor)
        return true
    }

    /**
     * Sends a queue and waits for the MediaSession's actual result.
     *
     * Success means the Service accepted the command, not that audio has decoded yet.
     * Data-source/decoder failures continue through Player.Listener and session extras.
     */
    suspend fun playQueueAndAwait(
        items: List<Media3PlaybackItem>,
        startIndex: Int = 0,
        navigationContext: PlaybackNavigationContext? = null,
    ) {
        val connected = awaitController()
        if (items.isEmpty()) throw IOException("播放队列为空，无法开始播放。")
        val command = SessionCommand(MusicMetaPlaybackService.CUSTOM_ACTION_PLAY_QUEUE, Bundle.EMPTY)
        if (!connected.isSessionCommandAvailable(command)) {
            throw IOException("播放服务尚未开放播放队列命令，请重新连接后重试。")
        }

        val future = connected.sendCustomCommand(
            command,
            MusicMetaPlaybackService.playQueueArgs(items, startIndex, navigationContext),
        )
        val result = withTimeoutOrNull(PLAY_QUEUE_COMMAND_TIMEOUT_MS) {
            suspendCancellableCoroutine<SessionResult> { continuation ->
                future.addListener({
                    if (!continuation.isActive) return@addListener
                    try {
                        continuation.resume(future.get())
                    } catch (error: Exception) {
                        val cause = (error as? ExecutionException)?.cause ?: error
                        if (continuation.isActive) continuation.resumeWithException(cause)
                    }
                }, mainExecutor)
            }
        } ?: throw IOException("等待播放服务响应超时；请求已发出，但服务没有确认接受播放队列。")

        if (result.resultCode != SessionResult.RESULT_SUCCESS) {
            val message = sessionCommandResultFailureMessage(result.resultCode)
            _snapshot.value = _snapshot.value.copy(connectionError = message)
            throw IOException(message)
        }
        _snapshot.value = _snapshot.value.copy(connectionError = null, playbackError = null)
    }

    /** Updates only the current item's public artwork URI; no request credentials are sent. */
    fun updateCurrentArtwork(mediaId: String, artworkUrl: String): Boolean {
        if (mediaId.isBlank() || artworkUrl.isBlank()) return false
        val connected = _controller.value ?: return false
        val command = SessionCommand(MusicMetaPlaybackService.CUSTOM_ACTION_UPDATE_ARTWORK, Bundle.EMPTY)
        if (!connected.isSessionCommandAvailable(command)) return false
        connected.sendCustomCommand(command, Bundle().apply {
            putString(MusicMetaPlaybackService.EXTRA_ARTWORK_MEDIA_ID, mediaId)
            putString(MusicMetaPlaybackService.EXTRA_ARTWORK_URL, artworkUrl)
        })
        return true
    }

    /** Submit the already-resolved next item; source lookup and URL resolution stay in UI/Provider. */
    fun queueNext(item: Media3PlaybackItem): Boolean {
        val connected = _controller.value ?: return false
        val command = SessionCommand(MusicMetaPlaybackService.CUSTOM_ACTION_QUEUE_NEXT, Bundle.EMPTY)
        if (!connected.isSessionCommandAvailable(command)) return false
        val future = connected.sendCustomCommand(
            command,
            MusicMetaPlaybackService.playQueueArgs(listOf(item), 0),
        )
        future.addListener({
            runCatching {
                val result = future.get()
                if (result.resultCode != androidx.media3.session.SessionResult.RESULT_SUCCESS) {
                    _snapshot.value = _snapshot.value.copy(
                        connectionError = "播放服务未接受下一首排队请求（${result.resultCode}）",
                    )
                }
            }.onFailure { error ->
                _snapshot.value = _snapshot.value.copy(
                    connectionError = error.message?.takeIf(String::isNotBlank) ?: "提交下一首排队请求失败",
                )
            }
        }, mainExecutor)
        return true
    }

    fun togglePlayPause() {
        val current = _controller.value ?: return
        if (current.isPlaying) current.pause() else current.play()
    }

    /** Let the service use its queue or service-owned online navigation in one path. */
    fun playQueuedNext(): Boolean {
        val current = _controller.value ?: return false
        if (!current.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)) return false
        current.seekToNextMediaItem()
        return true
    }

    fun playQueuedPrevious(): Boolean {
        val current = _controller.value ?: return false
        if (!current.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)) return false
        current.seekToPreviousMediaItem()
        return true
    }

    fun play() {
        _controller.value?.play()
    }

    fun pause() {
        _controller.value?.pause()
    }

    fun seekTo(positionMs: Int) {
        val current = _controller.value ?: return
        if (current.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) {
            current.seekTo(positionMs.coerceAtLeast(0).toLong())
        }
    }

    fun setPlaybackMode(mode: Int) {
        val current = _controller.value ?: return
        val normalized = mode.coerceIn(PLAYBACK_MODE_SEQUENTIAL, PLAYBACK_MODE_REPEAT_ONE)
        _snapshot.value = _snapshot.value.copy(playbackMode = normalized)
        val command = SessionCommand(
            MusicMetaPlaybackService.CUSTOM_ACTION_SET_PLAYBACK_MODE,
            Bundle.EMPTY,
        )
        if (current.isSessionCommandAvailable(command)) {
            current.sendCustomCommand(command, Bundle().apply {
                putInt(MusicMetaPlaybackService.EXTRA_PLAYBACK_MODE, normalized)
            })
            return
        }
        if (current.isCommandAvailable(Player.COMMAND_SET_REPEAT_MODE)) {
            current.repeatMode = musicMetaRepeatMode(normalized)
        }
        // MusicMetaQueueAwarePlayer maps this MediaSession command to PlaybackQueuePolicy.
        // Its ExoPlayer delegate remains shuffle-disabled; only the service coordinator changes.
        if (current.isCommandAvailable(Player.COMMAND_SET_SHUFFLE_MODE)) {
            current.shuffleModeEnabled = musicMetaShuffleModeEnabled(normalized)
        }
    }

    fun cyclePlaybackMode() {
        val mode = snapshot.value.playbackMode.coerceIn(
            PLAYBACK_MODE_SEQUENTIAL,
            PLAYBACK_MODE_REPEAT_ONE,
        )
        setPlaybackMode((mode + 1) % 3)
    }

    fun stop() {
        val current = _controller.value ?: return
        current.stop()
        if (current.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)) {
            current.clearMediaItems()
        }
    }

    fun release() {
        if (released) return
        released = true
        reconnectJob?.cancel()
        positionTicker?.cancel()
        navigationHandler = null
        val future = controllerFuture
        controllerFuture = null
        _controller.value = null
        if (future != null) {
            MediaController.releaseFuture(future)
        }
        scope.cancel()
        _snapshot.value = PlayerConnectionSnapshot()
    }

    private fun publishSnapshot(player: MediaController?) {
        if (player == null || _controller.value !== player) return
        val duration = player.duration.takeUnless { it == C.TIME_UNSET || it < 0L } ?: 0L
        val metadata = player.currentMediaItem?.mediaMetadata
        val extras = metadata?.extras ?: Bundle.EMPTY
        val current = _snapshot.value
        _snapshot.value = current.copy(
            isConnected = player.isConnected,
            mediaId = player.currentMediaItem?.mediaId,
            title = metadata?.title?.toString().orEmpty(),
            artist = metadata?.artist?.toString().orEmpty(),
            album = metadata?.albumTitle?.toString().orEmpty()
                .ifBlank { extras.getString(EXTRA_METADATA_ALBUM).orEmpty() },
            coverUrl = extras.getString(EXTRA_METADATA_COVER_URL).orEmpty(),
            sourceKey = extras.getString(EXTRA_METADATA_SOURCE_KEY),
            platform = extras.getString(EXTRA_METADATA_PLATFORM).orEmpty(),
            playlistMode = extras.getString(EXTRA_METADATA_PLAYLIST_MODE),
            playlistId = extras.getLong(EXTRA_METADATA_PLAYLIST_ID).takeIf { extras.containsKey(EXTRA_METADATA_PLAYLIST_ID) },
            trackId = extras.getLong(EXTRA_METADATA_TRACK_ID).takeIf { extras.containsKey(EXTRA_METADATA_TRACK_ID) },
            playlistPosition = extras.getInt(EXTRA_METADATA_PLAYLIST_POSITION, -1)
                .takeIf { extras.containsKey(EXTRA_METADATA_PLAYLIST_POSITION) && it >= 0 },
            playbackState = player.playbackState,
            isPlaying = player.isPlaying,
            isLoading = player.playbackState == Player.STATE_BUFFERING,
            playbackMode = when {
                player.repeatMode == Player.REPEAT_MODE_ONE -> PLAYBACK_MODE_REPEAT_ONE
                player.shuffleModeEnabled -> PLAYBACK_MODE_SHUFFLE
                else -> PLAYBACK_MODE_SEQUENTIAL
            },
            positionMs = player.currentPosition.coerceAtLeast(0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            durationMs = duration.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            connectionError = null,
        )
        if (player.isPlaying && positionTicker?.isActive != true) {
            positionTicker = scope.launch {
                while (isActive && _controller.value === player && player.isPlaying) {
                    delay(POSITION_UPDATE_INTERVAL_MS)
                    publishSnapshot(player)
                }
                positionTicker = null
            }
        }
    }

    private companion object {
        const val POSITION_UPDATE_INTERVAL_MS = 250L
        const val RECONNECT_DELAY_MS = 750L
        const val DEFAULT_CONNECT_TIMEOUT_MS = 15_000L
        const val PLAY_QUEUE_COMMAND_TIMEOUT_MS = 8_000L
    }
}
