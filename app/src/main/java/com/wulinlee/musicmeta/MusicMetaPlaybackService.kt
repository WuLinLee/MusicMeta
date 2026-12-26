@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.wulinlee.musicmeta

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/**
 * The single playback owner for MusicMeta.
 *
 * This Service exclusively owns the app's ExoPlayer and MediaSession. UI and floating-overlay
 * controls connect through MediaController; no Activity, Compose destination or overlay owns
 * a second Player or playback clock.
 */
class MusicMetaPlaybackService : MediaSessionService() {
    companion object {
        const val CUSTOM_ACTION_TOGGLE_OVERLAY = "com.wulinlee.musicmeta.media3.TOGGLE_OVERLAY"
        const val CUSTOM_ACTION_PLAY_QUEUE = "com.wulinlee.musicmeta.media3.PLAY_QUEUE"
        const val CUSTOM_ACTION_QUEUE_NEXT = "com.wulinlee.musicmeta.media3.QUEUE_NEXT"
        const val CUSTOM_ACTION_REQUEST_PREVIOUS = "com.wulinlee.musicmeta.media3.REQUEST_PREVIOUS"
        const val CUSTOM_ACTION_REQUEST_NEXT = "com.wulinlee.musicmeta.media3.REQUEST_NEXT"
        const val CUSTOM_ACTION_SET_PLAYBACK_MODE =
            "com.wulinlee.musicmeta.media3.SET_PLAYBACK_MODE"
        const val CUSTOM_ACTION_UPDATE_ARTWORK = "com.wulinlee.musicmeta.media3.UPDATE_ARTWORK"
        const val EXTRA_AUTOMATIC_ADVANCE = "musicmeta_automatic_advance"
        const val EXTRA_ARTWORK_MEDIA_ID = "musicmeta_artwork_media_id"
        const val EXTRA_ARTWORK_URL = "musicmeta_artwork_url"
        const val EXTRA_ITEMS = "musicmeta_media3_items"
        const val EXTRA_START_INDEX = "musicmeta_media3_start_index"
        const val EXTRA_PLAYBACK_MODE = "musicmeta_playback_mode"
        const val EXTRA_NAVIGATION_FAILURE_KIND = "musicmeta_navigation_failure_kind"
        const val EXTRA_NAVIGATION_FAILURE_SUMMARY = "musicmeta_navigation_failure_summary"
        const val EXTRA_NAVIGATION_EVENT_ID = "musicmeta_navigation_event_id"

        private const val EXTRA_URI = "uri"
        private const val EXTRA_MEDIA_ID = "media_id"
        private const val EXTRA_SOURCE_KEY = "source_key"
        private const val EXTRA_PLATFORM = "platform"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_ARTIST = "artist"
        private const val EXTRA_ALBUM = "album"
        private const val EXTRA_COVER_URL = "cover_url"
        private const val EXTRA_DURATION_MS = "duration_ms"
        private const val EXTRA_HEADERS = "headers"
        private const val EXTRA_PLAYLIST_MODE = "playlist_mode"
        private const val EXTRA_PLAYLIST_ID = "playlist_id"
        private const val EXTRA_TRACK_ID = "track_id"
        private const val EXTRA_PLAYLIST_POSITION = "playlist_position"
        private const val EXTRA_RETRY_COUNT = "retry_count"
        private const val EXTRA_NAVIGATION_CONTEXT = "musicmeta_navigation_context"
        const val EXTRA_PLAYBACK_FAILURE_KIND = "musicmeta_playback_failure_kind"
        const val EXTRA_PLAYBACK_FAILURE_SUMMARY = "musicmeta_playback_failure_summary"
        const val EXTRA_PLAYBACK_SOURCE_KEY = "musicmeta_playback_source_key"
        const val EXTRA_PLAYBACK_RETRY_RECOMMENDED = "musicmeta_playback_retry_recommended"

        fun sessionToken(context: android.content.Context): SessionToken =
            SessionToken(context, ComponentName(context, MusicMetaPlaybackService::class.java))

        /** Bundle format used by the future app-owned MediaController connection. */
        internal fun toBundle(item: Media3PlaybackItem): Bundle = Bundle().apply {
            putString(EXTRA_URI, item.uri.toString())
            putString(EXTRA_MEDIA_ID, item.mediaId)
            putString(EXTRA_SOURCE_KEY, item.sourceKey)
            putString(EXTRA_PLATFORM, item.platform)
            putString(EXTRA_TITLE, item.title)
            putString(EXTRA_ARTIST, item.artist)
            putString(EXTRA_ALBUM, item.album)
            putString(EXTRA_COVER_URL, item.coverUrl)
            putLong(EXTRA_DURATION_MS, item.durationMs.coerceAtLeast(0L))
            putBundle(EXTRA_HEADERS, Bundle().apply {
                item.requestHeaders.forEach { (key, value) -> putString(key, value) }
            })
            putString(EXTRA_PLAYLIST_MODE, item.playlistMode)
            item.playlistId?.let { putLong(EXTRA_PLAYLIST_ID, it) }
            item.trackId?.let { putLong(EXTRA_TRACK_ID, it) }
            item.playlistPosition?.takeIf { it >= 0 }?.let { putInt(EXTRA_PLAYLIST_POSITION, it) }
            putInt(EXTRA_RETRY_COUNT, item.retryCount.coerceAtLeast(0))
        }

        /** Explicit same-process queue payload for the app-owned MediaController. */
        internal fun playQueueArgs(
            items: List<Media3PlaybackItem>,
            startIndex: Int,
            navigationContext: PlaybackNavigationContext? = null,
        ): Bundle =
            Bundle().apply {
                putParcelableArrayList(EXTRA_ITEMS, ArrayList(items.map(::toBundle)))
                putInt(EXTRA_START_INDEX, startIndex.coerceAtLeast(0))
                navigationContext?.let {
                    putBundle(EXTRA_NAVIGATION_CONTEXT, it.toBundle())
                }
            }
    }

    private lateinit var exoPlayer: ExoPlayer
    private lateinit var session: MediaSession
    private lateinit var queueCoordinator: Media3PlaybackQueueCoordinator
    private lateinit var navigationCoordinator: PlaybackNavigationCoordinator
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var navigationJob: Job? = null
    private var navigationRequestId = 0L
    private var queueAwarePlayer: MusicMetaQueueAwarePlayer? = null
    private var shuffleEndAdvancePending = false
    private var endNavigationRequestedForMediaId: String? = null
    private var floatingOverlayEnabled = false
    private var overlayPreferences: SharedPreferences? = null
    private var navigationEventId = 0L

    private val overlayPreferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { preferences, key ->
            if (key == "floating_overlay_enabled") {
                floatingOverlayEnabled = preferences.getBoolean(key, false)
                if (::session.isInitialized) session.setMediaButtonPreferences(buildMediaButtons())
            }
        }

    private val toggleOverlayCommand = SessionCommand(CUSTOM_ACTION_TOGGLE_OVERLAY, Bundle.EMPTY)
    private val playQueueCommand = SessionCommand(CUSTOM_ACTION_PLAY_QUEUE, Bundle.EMPTY)
    private val queueNextCommand = SessionCommand(CUSTOM_ACTION_QUEUE_NEXT, Bundle.EMPTY)
    private val requestPreviousCommand = SessionCommand(CUSTOM_ACTION_REQUEST_PREVIOUS, Bundle.EMPTY)
    private val requestNextCommand = SessionCommand(CUSTOM_ACTION_REQUEST_NEXT, Bundle.EMPTY)
    private val setPlaybackModeCommand =
        SessionCommand(CUSTOM_ACTION_SET_PLAYBACK_MODE, Bundle.EMPTY)
    private val updateArtworkCommand = SessionCommand(CUSTOM_ACTION_UPDATE_ARTWORK, Bundle.EMPTY)

    override fun onCreate() {
        super.onCreate()
        overlayPreferences = getSharedPreferences("music_meta_settings", MODE_PRIVATE)
        floatingOverlayEnabled = overlayPreferences?.getBoolean("floating_overlay_enabled", false) ?: false
        val savedPlaybackMode = overlayPreferences
            ?.getInt("playback_mode", PLAYBACK_MODE_SEQUENTIAL)
            ?.coerceIn(PLAYBACK_MODE_SEQUENTIAL, PLAYBACK_MODE_REPEAT_ONE)
            ?: PLAYBACK_MODE_SEQUENTIAL
        queueCoordinator = Media3PlaybackQueueCoordinator()
        queueCoordinator.setShuffleEnabled(musicMetaShuffleModeEnabled(savedPlaybackMode))
        navigationCoordinator = PlaybackNavigationCoordinator(
            AndroidPlaybackNavigationResolver(this),
        )
        exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(MusicMetaMediaSourceFactory(this))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        // Never use ExoPlayer's internal randomizer as MusicMeta's queue policy.
        exoPlayer.setShuffleModeEnabled(false)
        exoPlayer.setRepeatMode(musicMetaRepeatMode(savedPlaybackMode))
        exoPlayer.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                shuffleEndAdvancePending = false
                endNavigationRequestedForMediaId = null
                val sequentialIndex = exoPlayer.currentMediaItemIndex
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                    exoPlayer.repeatMode != Player.REPEAT_MODE_ONE
                ) {
                    val policyTarget = queueCoordinator.automaticAdvanceTarget(sequentialIndex)
                    if (policyTarget != null) {
                        // Correct ExoPlayer's natural sequential transition before recording it
                        // as played. The queue policy must see the previous track as current.
                        exoPlayer.seekTo(policyTarget, C.TIME_UNSET)
                        return
                    }
                }
                queueCoordinator.onMediaItemTransition(sequentialIndex)
                updateConnectedControllerCommands()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState != Player.STATE_ENDED ||
                    exoPlayer.repeatMode == Player.REPEAT_MODE_ONE ||
                    shuffleEndAdvancePending ||
                    !automaticAdvanceNeedsQueueNavigation(servicePlaybackMode())
                ) return

                val currentMediaId = exoPlayer.currentMediaItem?.mediaId.orEmpty()
                if (currentMediaId.isBlank() || endNavigationRequestedForMediaId == currentMediaId) return

                // Prefer an already materialized service queue item. Otherwise the service-side
                // coordinator resolves online navigation from the submitted in-memory context.
                val nextIndex = queueCoordinator.nextIndex()
                if (queueCoordinator.shuffleEnabled && nextIndex != null) {
                    shuffleEndAdvancePending = true
                    exoPlayer.seekTo(nextIndex, 0L)
                    exoPlayer.prepare()
                    exoPlayer.play()
                    return
                }
                endNavigationRequestedForMediaId = currentMediaId
                val activeRequestTag = exoPlayer.currentMediaItem
                    ?.localConfiguration
                    ?.tag as? Media3RequestTag
                if (activeRequestTag?.isLocalMedia == true) {
                    publishNavigationEvent("PLAYBACK_BOUNDARY", "本地播放列表已结束。")
                    return
                }
                requestServiceNavigation(direction = 1, automaticAdvance = true)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                persistServicePlaybackMode()
            }
        })

        val mediaButtons = buildMediaButtons()
        val sessionActivity = PendingIntent.getActivity(
            this,
            2106,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val mediaSessionPlayer = MusicMetaQueueAwarePlayer(
            exoPlayer = exoPlayer,
            queueCoordinator = queueCoordinator,
            onQueueNavigationRequested = { direction, automatic ->
                requestServiceNavigation(direction, automatic)
            },
            onNavigationStateChanged = { updateConnectedControllerCommands() },
            onPlaybackModeChanged = { persistServicePlaybackMode() },
        )
        queueAwarePlayer = mediaSessionPlayer
        session = MediaSession.Builder(this, mediaSessionPlayer)
            .setId("MusicMetaMedia3Session")
            .setSessionActivity(sessionActivity)
            .setBitmapLoader(createMediaSessionBitmapLoader())
            .setMediaButtonPreferences(mediaButtons)
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                ): MediaSession.ConnectionResult {
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(mediaSession)
                        .setAvailableSessionCommands(sessionCommandsFor(controller))
                        .setAvailablePlayerCommands(playerCommandsFor(controller))
                        .build()
                }

                @Suppress("DEPRECATION")
                override fun onPlayerCommandRequest(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    playerCommand: Int,
                ): Int = SessionResult.RESULT_SUCCESS

                override fun onCustomCommand(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    customCommand: SessionCommand,
                    args: Bundle,
                ): ListenableFuture<SessionResult> {
                    return when (customCommand.customAction) {
                        CUSTOM_ACTION_UPDATE_ARTWORK -> {
                            if (controller.uid != android.os.Process.myUid()) {
                                Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_PERMISSION_DENIED))
                            } else {
                                val mediaId = args.getString(EXTRA_ARTWORK_MEDIA_ID).orEmpty()
                                val artworkUrl = args.getString(EXTRA_ARTWORK_URL).orEmpty()
                                val index = exoPlayer.currentMediaItemIndex
                                val updated = queueCoordinator.updateArtwork(index, mediaId, artworkUrl)
                                if (updated == null || index !in 0 until exoPlayer.mediaItemCount) {
                                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_BAD_VALUE))
                                } else {
                                    exoPlayer.replaceMediaItem(index, updated.toMediaItem())
                                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                                }
                            }
                        }
                        CUSTOM_ACTION_TOGGLE_OVERLAY -> {
                            FloatingMiniPlayerService.sendCommand(
                                this@MusicMetaPlaybackService,
                                FloatingMiniPlayerService.COMMAND_TOGGLE_OVERLAY,
                            )
                            Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }
                        CUSTOM_ACTION_PLAY_QUEUE -> {
                            if (controller.uid != android.os.Process.myUid()) {
                                Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_PERMISSION_DENIED))
                            } else {
                                val items = parseQueueItems(args)
                                if (items.isEmpty()) {
                                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_BAD_VALUE))
                                } else {
                                    playQueue(
                                        items = items,
                                        startIndex = args.getInt(EXTRA_START_INDEX, 0),
                                        navigationContext = playbackNavigationContextFromBundle(
                                            args.getBundle(EXTRA_NAVIGATION_CONTEXT),
                                        ),
                                    )
                                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                                }
                            }
                        }
                        CUSTOM_ACTION_REQUEST_PREVIOUS -> {
                            dispatchMediaNavigation(-1)
                            Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }
                        CUSTOM_ACTION_REQUEST_NEXT -> {
                            dispatchMediaNavigation(1)
                            Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }
                        CUSTOM_ACTION_SET_PLAYBACK_MODE -> {
                            if (controller.uid != android.os.Process.myUid()) {
                                Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_PERMISSION_DENIED))
                            } else {
                                applyServicePlaybackMode(args.getInt(EXTRA_PLAYBACK_MODE))
                                persistServicePlaybackMode()
                                Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                            }
                        }
                        CUSTOM_ACTION_QUEUE_NEXT -> {
                            if (controller.uid != android.os.Process.myUid()) {
                                Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_PERMISSION_DENIED))
                            } else {
                                val items = parseQueueItems(args)
                                if (items.size != 1) {
                                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_BAD_VALUE))
                                } else {
                                    queueNext(items.single())
                                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                                }
                            }
                        }
                        else -> Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
                    }
                }
            })
            .build()
        overlayPreferences?.registerOnSharedPreferenceChangeListener(overlayPreferenceListener)
        exoPlayer.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val failure = classifyMedia3PlaybackException(error)
                val requestTag = exoPlayer.currentMediaItem
                    ?.localConfiguration
                    ?.tag as? Media3RequestTag
                val isLocalMedia = requestTag?.isLocalMedia == true
                val retryRecommended = requestTag?.let {
                    shouldRetryMedia3OnlineStream(
                        failure = failure,
                        isLocalMedia = it.isLocalMedia,
                        retryCount = it.retryCount,
                    )
                } ?: false
                session.setSessionExtras(Bundle().apply {
                    putString(EXTRA_PLAYBACK_FAILURE_KIND, if (isLocalMedia) "LOCAL_FILE" else failure.kind.name)
                    putString(
                        EXTRA_PLAYBACK_FAILURE_SUMMARY,
                        if (isLocalMedia) localMediaPlaybackFailureSummary(error) else failure.safeSummary(),
                    )
                    putString(EXTRA_PLAYBACK_SOURCE_KEY, requestTag?.sourceKey)
                    putBoolean(EXTRA_PLAYBACK_RETRY_RECOMMENDED, retryRecommended)
                })
            }
        })
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession = session

    private fun playQueue(
        items: List<Media3PlaybackItem>,
        startIndex: Int = 0,
        navigationContext: PlaybackNavigationContext? = null,
    ) {
        if (items.isEmpty()) return
        navigationRequestId += 1L
        navigationJob?.cancel()
        navigationJob = null
        navigationCoordinator.setContext(navigationContext)
        val selectedIndex = startIndex.coerceIn(items.indices)
        session.setSessionExtras(Bundle.EMPTY)
        shuffleEndAdvancePending = false
        endNavigationRequestedForMediaId = null
        queueCoordinator.setQueue(items, selectedIndex)
        exoPlayer.setMediaItems(items.map(Media3PlaybackItem::toMediaItem), selectedIndex, C.TIME_UNSET)
        exoPlayer.prepare()
        exoPlayer.play()
        updateConnectedControllerCommands()
    }

    private fun queueNext(item: Media3PlaybackItem) {
        if (exoPlayer.mediaItemCount == 0 || exoPlayer.currentMediaItemIndex == C.INDEX_UNSET) {
            playQueue(listOf(item), 0)
            return
        }
        val currentIndex = exoPlayer.currentMediaItemIndex
        val insertionIndex = (currentIndex + 1).coerceAtMost(exoPlayer.mediaItemCount)
        if (insertionIndex < exoPlayer.mediaItemCount) {
            exoPlayer.removeMediaItem(insertionIndex)
        }
        queueCoordinator.setQueuedNext(item)
        exoPlayer.addMediaItem(insertionIndex, item.toMediaItem())
        session.setSessionExtras(Bundle.EMPTY)
        shuffleEndAdvancePending = false
        endNavigationRequestedForMediaId = null
        updateConnectedControllerCommands()
    }

    private fun parseQueueItems(args: Bundle): List<Media3PlaybackItem> {
        @Suppress("DEPRECATION")
        val itemBundles = args.getParcelableArrayList<Bundle>(EXTRA_ITEMS).orEmpty()
        val parsed = itemBundles.map { item ->
            val uri = item.getString(EXTRA_URI).orEmpty()
            val normalizedUri = normalizePlaybackUri(uri)
            val mediaId = item.getString(EXTRA_MEDIA_ID).orEmpty()
            val sourceKey = item.getString(EXTRA_SOURCE_KEY).orEmpty()
            if (normalizedUri == null || mediaId.isBlank() || sourceKey.isBlank()) return emptyList()

            val headersBundle = item.getBundle(EXTRA_HEADERS) ?: Bundle.EMPTY
            val headers = headersBundle.keySet().associateWith { key ->
                headersBundle.getString(key).orEmpty()
            }.filterValues(String::isNotBlank)
            Media3PlaybackItem(
                mediaId = mediaId,
                uri = normalizedUri,
                sourceKey = sourceKey,
                platform = item.getString(EXTRA_PLATFORM).orEmpty(),
                title = item.getString(EXTRA_TITLE).orEmpty(),
                artist = item.getString(EXTRA_ARTIST).orEmpty(),
                album = item.getString(EXTRA_ALBUM).orEmpty(),
                coverUrl = item.getString(EXTRA_COVER_URL).orEmpty(),
                durationMs = item.getLong(EXTRA_DURATION_MS, 0L).coerceAtLeast(0L),
                requestHeaders = headers,
                playlistMode = item.getString(EXTRA_PLAYLIST_MODE),
                playlistId = item.getLong(EXTRA_PLAYLIST_ID).takeIf { item.containsKey(EXTRA_PLAYLIST_ID) },
                trackId = item.getLong(EXTRA_TRACK_ID).takeIf { item.containsKey(EXTRA_TRACK_ID) },
                playlistPosition = item.getInt(EXTRA_PLAYLIST_POSITION, -1)
                    .takeIf { item.containsKey(EXTRA_PLAYLIST_POSITION) && it >= 0 },
                retryCount = item.getInt(EXTRA_RETRY_COUNT, 0).coerceAtLeast(0),
            )
        }
        return parsed
    }

    private fun buildMediaButtons(): List<CommandButton> = listOf(
        CommandButton.Builder(CommandButton.ICON_PREVIOUS)
            .setDisplayName("上一首")
            .setPlayerCommand(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .setSlots(CommandButton.SLOT_BACK)
            .build(),
        CommandButton.Builder(CommandButton.ICON_PLAY)
            .setDisplayName("播放 / 暂停")
            .setPlayerCommand(Player.COMMAND_PLAY_PAUSE)
            .setSlots(CommandButton.SLOT_CENTRAL)
            .build(),
        CommandButton.Builder(CommandButton.ICON_NEXT)
            .setDisplayName("下一首")
            .setPlayerCommand(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .setSlots(CommandButton.SLOT_FORWARD)
            .build(),
        CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setCustomIconResId(if (floatingOverlayEnabled) R.drawable.lucide_toggle_right else R.drawable.lucide_toggle_left)
            .setDisplayName(if (floatingOverlayEnabled) "关闭悬浮窗" else "开启悬浮窗")
            .setSessionCommand(toggleOverlayCommand)
            .setEnabled(true)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build(),
    )

    private fun sessionCommandsFor(controller: MediaSession.ControllerInfo) =
        MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
            .buildUpon()
            .add(toggleOverlayCommand)
            .add(requestPreviousCommand)
            .add(requestNextCommand)
            .apply {
                if (controller.uid == android.os.Process.myUid()) {
                    add(playQueueCommand)
                    add(queueNextCommand)
                    add(updateArtworkCommand)
                    add(setPlaybackModeCommand)
                }
            }
            .build()

    private fun playerCommandsFor(controller: MediaSession.ControllerInfo): Player.Commands {
        return queueNavigationCommands(
            MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS,
            hasQueue = queueCoordinator.canNavigate,
            // The service-side coordinator is always available for queued or single-item online
            // playback, regardless of whether an Activity or Compose destination is alive.
            hasAppNavigation = true,
        )
    }

    private fun updateConnectedControllerCommands() {
        if (!::session.isInitialized) return
        queueAwarePlayer?.refreshQueueState()
        session.connectedControllers.forEach { controller ->
            session.setAvailableCommands(
                controller,
                sessionCommandsFor(controller),
                playerCommandsFor(controller),
            )
        }
    }

    private fun dispatchMediaNavigation(direction: Int) {
        val targetIndex = if (direction < 0) {
            queueCoordinator.takePreviousIndex()
        } else {
            queueCoordinator.nextIndex()
        }
        if (targetIndex != null) {
            exoPlayer.seekTo(targetIndex, C.TIME_UNSET)
        } else {
            requestServiceNavigation(direction, automaticAdvance = false)
        }
    }

    private fun requestServiceNavigation(direction: Int, automaticAdvance: Boolean) {
        if (navigationJob?.isActive == true) return
        val requestId = ++navigationRequestId
        navigationJob = serviceScope.launch {
            try {
                val outcome = navigationCoordinator.navigate(
                    direction = direction,
                    playbackMode = servicePlaybackMode(),
                    automaticAdvance = automaticAdvance,
                )
                when (outcome) {
                    is PlaybackNavigationOutcome.Playing -> {
                        session.setSessionExtras(Bundle.EMPTY)
                        playServiceNavigationItem(outcome.item)
                    }
                    is PlaybackNavigationOutcome.AtBoundary -> {
                        publishNavigationEvent("PLAYBACK_BOUNDARY", outcome.message)
                    }
                    is PlaybackNavigationOutcome.Failed -> {
                        publishNavigationEvent(outcome.kind, outcome.message)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } finally {
                if (navigationRequestId == requestId) navigationJob = null
            }
        }
    }

    private fun playServiceNavigationItem(item: Media3PlaybackItem) {
        shuffleEndAdvancePending = false
        endNavigationRequestedForMediaId = null
        queueCoordinator.setQueue(listOf(item), 0)
        exoPlayer.setMediaItems(listOf(item.toMediaItem()), 0, C.TIME_UNSET)
        exoPlayer.prepare()
        exoPlayer.play()
        updateConnectedControllerCommands()
    }

    private fun publishNavigationEvent(kind: String, summary: String) {
        navigationEventId += 1L
        session.setSessionExtras(Bundle().apply {
            putString(EXTRA_NAVIGATION_FAILURE_KIND, kind)
            putString(EXTRA_NAVIGATION_FAILURE_SUMMARY, summary)
            putLong(EXTRA_NAVIGATION_EVENT_ID, navigationEventId)
        })
    }

    private fun servicePlaybackMode(): Int = when {
        exoPlayer.repeatMode == Player.REPEAT_MODE_ONE -> PLAYBACK_MODE_REPEAT_ONE
        queueCoordinator.shuffleEnabled -> PLAYBACK_MODE_SHUFFLE
        else -> PLAYBACK_MODE_SEQUENTIAL
    }

    private fun applyServicePlaybackMode(mode: Int) {
        val normalized = mode.coerceIn(PLAYBACK_MODE_SEQUENTIAL, PLAYBACK_MODE_REPEAT_ONE)
        exoPlayer.repeatMode = musicMetaRepeatMode(normalized)
        queueCoordinator.setShuffleEnabled(musicMetaShuffleModeEnabled(normalized))
        updateConnectedControllerCommands()
    }

    private fun persistServicePlaybackMode() {
        if (!::exoPlayer.isInitialized || !::queueCoordinator.isInitialized) return
        overlayPreferences?.edit()
            ?.putInt("playback_mode", servicePlaybackMode())
            ?.apply()
    }

    private fun createMediaSessionBitmapLoader(): CacheBitmapLoader {
        val client = OkHttpClient.Builder()
            .addNetworkInterceptor(SameOriginCookieNetworkInterceptor())
            .build()
        val artworkUpstream = OkHttpDataSource.Factory(client)
        val artworkResolving = ResolvingDataSource.Factory(artworkUpstream) { dataSpec ->
            val headers = media3RequestHeaders(
                scheme = dataSpec.uri.scheme,
                host = dataSpec.uri.host,
                suppliedHeaders = mapOf(
                    "User-Agent" to DEFAULT_PREVIEW_STREAM_USER_AGENT,
                    "Accept" to "image/avif,image/webp,image/apng,image/*,*/*;q=0.8",
                ),
            )
            if (headers.isEmpty()) dataSpec else dataSpec.withRequestHeaders(headers)
        }
        val artworkDataSourceFactory: DataSource.Factory = DefaultDataSource.Factory(this, artworkResolving)
        val loader = DataSourceBitmapLoader.Builder(this)
            .setDataSourceFactory(artworkDataSourceFactory)
            .setMakeShared(true)
            .build()
        return CacheBitmapLoader(loader)
    }

    override fun onDestroy() {
        navigationJob?.cancel()
        serviceScope.cancel()
        overlayPreferences?.unregisterOnSharedPreferenceChangeListener(overlayPreferenceListener)
        if (::session.isInitialized) session.release()
        if (::exoPlayer.isInitialized) exoPlayer.release()
        super.onDestroy()
    }
}
