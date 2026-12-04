package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class Media3PlaybackQueueTest {
    private fun item(
        index: Int,
        sourceKey: String = "source:$index",
        playlistTrackId: Long? = null,
    ) = Media3PlaybackItem(
        mediaId = "media:$index",
        uri = "https://media.example/$index.flac",
        sourceKey = sourceKey,
        title = "Track $index",
        artist = "Artist",
        playlistMode = playlistTrackId?.let { "playlist" },
        playlistId = playlistTrackId?.let { 77L },
        trackId = playlistTrackId,
    )

    @Test
    fun sequentialQueueUsesOriginalOrder() {
        val queue = Media3PlaybackQueueCoordinator(Random(1))
        queue.setQueue((0..3).map { item(it) }, startIndex = 1)
        assertEquals(2, queue.nextIndex())
        assertEquals(0, queue.previousIndex())
        assertEquals(0, queue.takePreviousIndex())
        assertFalse(queue.shuffleEnabled)
    }

    @Test
    fun shuffleCandidatesExcludeCurrentAndRecentlyPlayedPositions() {
        val queue = Media3PlaybackQueueCoordinator(Random(2))
        queue.setQueue((0..4).map { item(it) }, startIndex = 0)
        queue.onMediaItemTransition(2)
        assertEquals(listOf(1, 3, 4), queue.shuffleCandidateIndices())
    }

    @Test
    fun shuffleCandidatesAlsoExcludeKnownRecentTrackKeys() {
        val queue = Media3PlaybackQueueCoordinator(Random(3))
        queue.setQueue(
            listOf(item(0), item(1, "same-track"), item(2), item(3, "same-track")),
            startIndex = 0,
        )
        queue.onMediaItemTransition(1)
        assertEquals(listOf(2), queue.shuffleCandidateIndices())
    }

    @Test
    fun recentHistoryFallsBackWhenEveryAlternativeIsRecent() {
        val queue = Media3PlaybackQueueCoordinator(Random(4))
        queue.setQueue((0..2).map { item(it) }, startIndex = 0)
        queue.onMediaItemTransition(1)
        queue.onMediaItemTransition(2)
        assertEquals(listOf(0, 1), queue.shuffleCandidateIndices())
    }

    @Test
    fun automaticShuffleAdvanceUsesHistoryBeforeRecordingSequentialTransition() {
        val queue = Media3PlaybackQueueCoordinator(Random(10))
        queue.setQueue((0..5).map { item(it) }, startIndex = 0)
        queue.setShuffleEnabled(true)
        queue.onMediaItemTransition(1)

        val candidatesBeforeAutoTransition = queue.shuffleCandidateIndices()
        val sequentialIndex = 2
        val policyTarget = queue.automaticAdvanceTarget(sequentialIndex)

        assertTrue(candidatesBeforeAutoTransition.contains(policyTarget))
        assertFalse(policyTarget == 0 || policyTarget == 1)
        assertEquals(1, queue.currentIndex)
    }

    @Test
    fun automaticAdvanceDoesNotOverrideSequentialModeOrChosenNextItem() {
        val sequential = Media3PlaybackQueueCoordinator(Random(11))
        sequential.setQueue((0..2).map { item(it) }, startIndex = 0)
        assertEquals(null, sequential.automaticAdvanceTarget(1))

        val shuffle = Media3PlaybackQueueCoordinator(Random(12))
        shuffle.setQueue((0..1).map { item(it) }, startIndex = 0)
        shuffle.setShuffleEnabled(true)
        assertEquals(null, shuffle.automaticAdvanceTarget(1))
    }

    @Test
    fun queueRetainsPlaylistIdentityAndDoesNotCreateAnExtraNextItem() {
        val queue = Media3PlaybackQueueCoordinator(Random(5))
        queue.setQueue(listOf(item(10, playlistTrackId = 12L)), startIndex = 0)
        assertTrue(queue.currentIndex == 0)
        assertEquals(null, queue.nextIndex())
    }

    @Test
    fun queuedNextIsAddedAfterCurrentAndCanBeReplaced() {
        val queue = Media3PlaybackQueueCoordinator(Random(6))
        queue.setQueue(listOf(item(1)), startIndex = 0)

        queue.setQueuedNext(item(2))
        assertEquals(0, queue.currentIndex)
        assertEquals(1, queue.nextIndex())

        queue.setQueuedNext(item(3))
        assertEquals(0, queue.currentIndex)
        assertEquals(1, queue.nextIndex())

        queue.onMediaItemTransition(1)
        assertEquals(1, queue.currentIndex)
        assertEquals(null, queue.nextIndex())
    }

    @Test
    fun queuedNextTakesPriorityOverShuffleUntilItStarts() {
        val queue = Media3PlaybackQueueCoordinator(Random(99))
        queue.setQueue((0..5).map { item(it) }, startIndex = 0)
        queue.setShuffleEnabled(true)
        queue.setQueuedNext(item(9))

        assertEquals(1, queue.nextIndex())
        assertEquals(null, queue.automaticAdvanceTarget(1))

        queue.onMediaItemTransition(1)
        val candidatesAfterQueuedItemStarts = queue.shuffleCandidateIndices()
        assertEquals(listOf(2, 3, 4, 5), candidatesAfterQueuedItemStarts)
        assertTrue(candidatesAfterQueuedItemStarts.contains(queue.nextIndex()))
        assertTrue(queue.shuffleEnabled)
    }

    @Test
    fun shufflePreviousPopsTheMostRecentlyPlayedItemAndDoesNotBounceBack() {
        val queue = Media3PlaybackQueueCoordinator(Random(15))
        queue.setQueue((0..5).map { item(it) }, startIndex = 0)
        queue.setShuffleEnabled(true)
        queue.onMediaItemTransition(3)
        queue.onMediaItemTransition(1)
        queue.onMediaItemTransition(5)

        assertEquals(1, queue.previousIndex())
        val previous = queue.takePreviousIndex()
        assertEquals(1, previous)
        queue.onMediaItemTransition(previous!!)

        assertEquals(3, queue.previousIndex())
        assertEquals(3, queue.takePreviousIndex())
        queue.onMediaItemTransition(3)
        assertEquals(0, queue.previousIndex())
    }

    @Test
    fun shufflePreviousDoesNotFallBackToAnOrdinalIndexWhenHistoryIsEmpty() {
        val queue = Media3PlaybackQueueCoordinator(Random(16))
        queue.setQueue((0..3).map { item(it) }, startIndex = 2)
        queue.setShuffleEnabled(true)

        assertEquals(null, queue.previousIndex())
        assertEquals(null, queue.takePreviousIndex())
    }


    @Test
    fun navigationCommandsAreEnabledOnlyWhenAQueueExists() {
        val base = androidx.media3.common.Player.Commands.Builder()
            .add(androidx.media3.common.Player.COMMAND_PLAY_PAUSE)
            .build()

        val empty = queueNavigationCommands(base, hasQueue = false)
        assertTrue(empty.contains(androidx.media3.common.Player.COMMAND_PLAY_PAUSE))
        assertFalse(empty.contains(androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS))
        assertFalse(empty.contains(androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM))
        assertFalse(empty.contains(androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT))
        assertFalse(empty.contains(androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM))

        val queued = queueNavigationCommands(base, hasQueue = true)
        assertTrue(queued.contains(androidx.media3.common.Player.COMMAND_PLAY_PAUSE))
        assertTrue(queued.contains(androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS))
        assertTrue(queued.contains(androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM))
        assertTrue(queued.contains(androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT))
        assertTrue(queued.contains(androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM))
    }

}
