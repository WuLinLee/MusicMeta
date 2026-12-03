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

/** Service-owned queue state; random candidates always come from PlaybackQueuePolicy. */
internal class Media3PlaybackQueueCoordinator(
    private val random: Random = Random.Default,
) {
    private var items: List<Media3PlaybackItem> = emptyList()
    private var recentPositionOrder: List<Int> = emptyList()
    private var recentTrackKeys: List<String> = emptyList()
    private var queuedNextIndex: Int? = null

    var currentIndex: Int = C.INDEX_UNSET
        private set

    var shuffleEnabled: Boolean = false
        private set

    fun setQueue(queue: List<Media3PlaybackItem>, startIndex: Int = 0) {
        items = queue.toList()
        recentPositionOrder = emptyList()
        recentTrackKeys = emptyList()
        queuedNextIndex = null
        currentIndex = if (items.isEmpty()) C.INDEX_UNSET else startIndex.coerceIn(items.indices)
        rememberCurrent()
    }

    fun setShuffleEnabled(enabled: Boolean) {
        shuffleEnabled = enabled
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

    fun previousIndex(): Int? = (currentIndex - 1).takeIf { it in items.indices }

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

/**
 * MediaSession-facing Player adapter. ExoPlayer's own shuffle remains disabled; a shuffle
 * request is surfaced as state and next-item seeks are routed through MusicMeta's queue policy.
 */
internal class MusicMetaQueueAwarePlayer(
    private val exoPlayer: ExoPlayer,
    private val queueCoordinator: Media3PlaybackQueueCoordinator,
) : ForwardingSimpleBasePlayer(exoPlayer) {
    override fun getState(): SimpleBasePlayer.State =
        super.getState().buildUpon()
            .setShuffleModeEnabled(queueCoordinator.shuffleEnabled)
            .build()

    override fun handleSetShuffleModeEnabled(shuffleModeEnabled: Boolean): ListenableFuture<*> {
        queueCoordinator.setShuffleEnabled(shuffleModeEnabled)
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(
        mediaItemIndex: Int,
        positionMs: Long,
        seekCommand: Int,
    ): ListenableFuture<*> {
        val isNextCommand = seekCommand == Player.COMMAND_SEEK_TO_NEXT ||
            seekCommand == Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
        if (isNextCommand && queueCoordinator.shuffleEnabled) {
            val nextIndex = queueCoordinator.nextIndex()
            if (nextIndex != null) exoPlayer.seekTo(nextIndex, C.TIME_UNSET)
            return Futures.immediateVoidFuture()
        }
        return super.handleSeek(mediaItemIndex, positionMs, seekCommand)
    }
}
