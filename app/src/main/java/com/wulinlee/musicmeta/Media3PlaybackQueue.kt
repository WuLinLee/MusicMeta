@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.wulinlee.musicmeta

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.exoplayer.ExoPlayer
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlin.random.Random

internal data class LocalPlaybackQueuePlan(
    val items: List<Media3PlaybackItem>,
    val startIndex: Int,
)

/** Build the complete visible local queue and locate the selected local track. */
internal fun localPlaybackQueuePlan(
    queue: List<FlacSiteSong>,
    currentMediaId: String,
): LocalPlaybackQueuePlan? {
    val items = queue.asSequence()
        .filter { it.platform == "local" && it.id.isNotBlank() }
        .map { song ->
            val mediaId = "local:${song.id}"
            Media3PlaybackItem(
                mediaId = mediaId,
                uri = song.id,
                sourceKey = mediaId,
                title = song.title,
                artist = song.artist,
                album = song.album,
                coverUrl = song.coverUrl,
                durationMs = song.durationMs.takeIf { it > 0L }
                    ?: song.time.toLongOrNull()?.coerceAtLeast(0L)
                    ?: 0L,
                platform = "local",
            )
        }
        .toList()
    val startIndex = items.indexOfFirst { it.mediaId == currentMediaId }
    return if (startIndex >= 0) LocalPlaybackQueuePlan(items, startIndex) else null
}

/** Service-owned queue state; random candidates always come from PlaybackQueuePolicy. */
internal class Media3PlaybackQueueCoordinator(
    private val random: Random = Random.Default,
) {
    private var items: List<Media3PlaybackItem> = emptyList()
    private var recentPositionOrder: List<Int> = emptyList()
    private var recentTrackKeys: List<String> = emptyList()
    private var playbackHistory: List<Int> = emptyList()
    private var pendingHistoryBackIndex: Int? = null
    private var queuedNextIndex: Int? = null

    var currentIndex: Int = C.INDEX_UNSET
        private set

    val hasQueue: Boolean
        get() = items.isNotEmpty() && currentIndex in items.indices

    val canNavigate: Boolean
        get() = hasQueue && if (shuffleEnabled) {
            shuffleCandidateIndices().isNotEmpty() || playbackHistory.any { it in items.indices }
        } else {
            currentIndex > 0 || currentIndex < items.lastIndex
        }

    var shuffleEnabled: Boolean = false
        private set

    fun setQueue(queue: List<Media3PlaybackItem>, startIndex: Int = 0) {
        items = queue.toList()
        recentPositionOrder = emptyList()
        recentTrackKeys = emptyList()
        playbackHistory = emptyList()
        pendingHistoryBackIndex = null
        queuedNextIndex = null
        currentIndex = if (items.isEmpty()) C.INDEX_UNSET else startIndex.coerceIn(items.indices)
        rememberCurrent()
    }

    fun setShuffleEnabled(enabled: Boolean) {
        shuffleEnabled = enabled
    }

    /** Replaces only the display artwork for the current Media3 item. */
    fun updateArtwork(index: Int, mediaId: String, coverUrl: String): Media3PlaybackItem? {
        if (index !in items.indices || coverUrl.isBlank()) return null
        val current = items[index]
        if (current.mediaId != mediaId) return null
        val updated = current.copy(coverUrl = coverUrl)
        items = items.toMutableList().also { it[index] = updated }
        return updated
    }

    /** Replace the current item's single queued successor without changing prior history. */
    fun setQueuedNext(item: Media3PlaybackItem) {
        if (items.isEmpty() || currentIndex !in items.indices) {
            setQueue(listOf(item))
            return
        }
        val nextIndex = currentIndex + 1
        val updated = items.toMutableList()
        if (nextIndex in updated.indices) {
            updated[nextIndex] = item
        } else {
            updated.add(item)
        }
        items = updated
        queuedNextIndex = nextIndex
        recentPositionOrder = recentPositionOrder.filter { it in items.indices }
    }

    fun onMediaItemTransition(index: Int) {
        if (index !in items.indices) return
        val previousIndex = currentIndex
        if (previousIndex in items.indices && previousIndex != index) {
            if (pendingHistoryBackIndex == index) {
                // Returning to an already played entry must not push the track we just left
                // back onto the stack, otherwise Previous would oscillate between two items.
                pendingHistoryBackIndex = null
            } else {
                playbackHistory = rememberPlayedQueuePosition(playbackHistory, previousIndex)
            }
        }
        currentIndex = index
        if (queuedNextIndex == index) queuedNextIndex = null
        rememberCurrent()
    }

    fun shuffleCandidateIndices(): List<Int> {
        if (items.isEmpty() || currentIndex !in items.indices) return emptyList()
        return shuffleCandidatePositions(
            totalCount = items.size,
            currentIndex = currentIndex,
            recentPositions = recentPositionOrder.toSet(),
            recentTrackKeys = recentTrackKeys.toSet(),
            trackKeyAt = { index -> items.getOrNull(index)?.sourceKey?.takeIf(String::isNotBlank) },
        )
    }

    fun nextIndex(): Int? {
        if (items.isEmpty() || currentIndex !in items.indices) return items.indices.firstOrNull()
        queuedNextIndex?.takeIf { it in items.indices && it > currentIndex }?.let { return it }
        return if (shuffleEnabled) {
            shuffleCandidateIndices().takeIf { it.isNotEmpty() }?.random(random)
        } else {
            (currentIndex + 1).takeIf { it in items.indices }
        }
    }

    /**
     * ExoPlayer's internal shuffle stays disabled. When it naturally advances the playlist,
     * choose the policy-owned target using the history as it stood before that auto transition.
     * A null result means sequential mode is active or the natural next item is the chosen one.
     */
    fun automaticAdvanceTarget(sequentialIndex: Int): Int? {
        if (!shuffleEnabled || sequentialIndex !in items.indices) return null
        return nextIndex()?.takeIf { it != sequentialIndex }
    }

    fun previousIndex(): Int? = if (shuffleEnabled) {
        playbackHistory.lastOrNull()?.takeIf { it in items.indices }
    } else {
        (currentIndex - 1).takeIf { it in items.indices }
    }

    /** Consumes the true play history in shuffle mode, not a random or ordinal predecessor. */
    fun takePreviousIndex(): Int? {
        if (!shuffleEnabled) return previousIndex()
        val (target, remaining) = popPlayedQueuePosition(playbackHistory)
        if (target !in items.indices) {
            playbackHistory = remaining
            return null
        }
        playbackHistory = remaining
        pendingHistoryBackIndex = target
        return target
    }

    private fun rememberCurrent() {
        val item = items.getOrNull(currentIndex) ?: return
        recentPositionOrder = (recentPositionOrder.filterNot { it == currentIndex } + currentIndex)
            .takeLast(12)
        recentTrackKeys = rememberRecentTrackKeys(
            previousKeys = recentTrackKeys,
            sourceKey = item.sourceKey,
            playlistMode = item.playlistMode,
            playlistId = item.playlistId,
            trackId = item.trackId,
            maxEntries = 12,
        )
    }
}

/** Exact Media3 skip commands exposed for a service queue or app-navigation fallback. */
internal fun queueNavigationCommandIds(
    hasQueue: Boolean,
    hasAppNavigation: Boolean = false,
): IntArray =
    if (!hasQueue && !hasAppNavigation) {
        intArrayOf()
    } else {
        intArrayOf(
            Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_NEXT,
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        )
    }

/** Keep standard skip commands available whenever either navigation path can handle them. */
internal fun queueNavigationCommands(
    commands: Player.Commands,
    hasQueue: Boolean,
    hasAppNavigation: Boolean = false,
): Player.Commands {
    val queueCommands = queueNavigationCommandIds(hasQueue, hasAppNavigation)
    if (queueCommands.isEmpty()) return commands
    return commands.buildUpon().addAll(*queueCommands).build()
}

/**
 * MediaSession-facing Player adapter. ExoPlayer's own shuffle remains disabled; a shuffle
 * request is surfaced as state and previous / next seeks are routed through MusicMeta's queue policy.
 */
internal class MusicMetaQueueAwarePlayer(
    private val exoPlayer: ExoPlayer,
    private val queueCoordinator: Media3PlaybackQueueCoordinator,
    private val onQueueNavigationRequested: (direction: Int, automaticAdvance: Boolean) -> Unit,
    private val onNavigationStateChanged: () -> Unit = {},
    private val onPlaybackModeChanged: () -> Unit = {},
) : ForwardingSimpleBasePlayer(exoPlayer) {
    override fun getState(): SimpleBasePlayer.State {
        val state = super.getState()
        return state.buildUpon()
            .setAvailableCommands(
                queueNavigationCommands(
                    state.availableCommands,
                    hasQueue = queueCoordinator.canNavigate,
                    // The app-navigation callback is always installed; it logs and reports
                    // an unavailable foreground controller rather than silently dropping input.
                    hasAppNavigation = true,
                ),
            )
            .setShuffleModeEnabled(queueCoordinator.shuffleEnabled)
            .build()
    }

    /** Re-read queue and app-navigation capabilities after service-owned state changes. */
    fun refreshQueueState() {
        invalidateState()
    }

    override fun handleSetShuffleModeEnabled(shuffleModeEnabled: Boolean): ListenableFuture<*> {
        queueCoordinator.setShuffleEnabled(shuffleModeEnabled)
        invalidateState()
        onPlaybackModeChanged()
        onNavigationStateChanged()
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(
        mediaItemIndex: Int,
        positionMs: Long,
        seekCommand: Int,
    ): ListenableFuture<*> {
        val isPreviousCommand = seekCommand == Player.COMMAND_SEEK_TO_PREVIOUS ||
            seekCommand == Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
        val isNextCommand = seekCommand == Player.COMMAND_SEEK_TO_NEXT ||
            seekCommand == Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
        if (isPreviousCommand) {
            val previousIndex = queueCoordinator.takePreviousIndex()
            if (previousIndex != null) {
                exoPlayer.seekTo(previousIndex, C.TIME_UNSET)
            } else {
                onQueueNavigationRequested(-1, false)
            }
            return Futures.immediateVoidFuture()
        }
        if (isNextCommand) {
            val nextIndex = queueCoordinator.nextIndex()
            if (nextIndex != null) {
                exoPlayer.seekTo(nextIndex, C.TIME_UNSET)
            } else {
                onQueueNavigationRequested(1, false)
            }
            return Futures.immediateVoidFuture()
        }
        return super.handleSeek(mediaItemIndex, positionMs, seekCommand)
    }
}
