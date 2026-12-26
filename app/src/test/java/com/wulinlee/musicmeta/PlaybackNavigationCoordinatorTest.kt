package com.wulinlee.musicmeta

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlaybackNavigationCoordinatorTest {
    @Test
    fun automaticSingleRepeatStaysInPlayerWhileOtherModesNeedQueueNavigation() {
        assertFalse(automaticAdvanceNeedsQueueNavigation(PLAYBACK_MODE_REPEAT_ONE))
        assertTrue(automaticAdvanceNeedsQueueNavigation(PLAYBACK_MODE_SEQUENTIAL))
        assertTrue(automaticAdvanceNeedsQueueNavigation(PLAYBACK_MODE_SHUFFLE))
    }

    @Test
    fun sequentialSourceQueueUsesSelectedProviderAndReachesItsBoundary() = runTest {
        val resolver = FakeResolver()
        val coordinator = PlaybackNavigationCoordinator(resolver)
        coordinator.setContext(sourceContext(currentIndex = 0, count = 2))

        val next = coordinator.navigate(
            direction = 1,
            playbackMode = PLAYBACK_MODE_SEQUENTIAL,
            automaticAdvance = true,
        )
        val end = coordinator.navigate(
            direction = 1,
            playbackMode = PLAYBACK_MODE_SEQUENTIAL,
            automaticAdvance = true,
        )

        assertTrue(next is PlaybackNavigationOutcome.Playing)
        assertTrue(end is PlaybackNavigationOutcome.AtBoundary)
        assertEquals("gdstudio", resolver.contexts.single().backend)
        assertEquals("netease", resolver.contexts.single().platform)
    }

    @Test
    fun shuffleAvoidsRecentTracksAndPreviousReturnsActualHistory() = runTest {
        val resolver = FakeResolver()
        val coordinator = PlaybackNavigationCoordinator(resolver, Random(7))
        coordinator.setContext(sourceContext(currentIndex = 0, count = 5))

        val first = coordinator.navigate(1, PLAYBACK_MODE_SHUFFLE, true)
        val firstKey = (first as PlaybackNavigationOutcome.Playing).target
        val second = coordinator.navigate(1, PLAYBACK_MODE_SHUFFLE, true)
        val secondKey = (second as PlaybackNavigationOutcome.Playing).target
        val previous = coordinator.navigate(-1, PLAYBACK_MODE_SHUFFLE, false)

        assertNotEquals("netease:0", firstKey)
        assertNotEquals(firstKey, secondKey)
        assertEquals(firstKey, (previous as PlaybackNavigationOutcome.Playing).target)
    }

    @Test
    fun playlistNavigationLoadsTheTargetHundredTrackBatch() = runTest {
        val resolver = FakeResolver()
        val coordinator = PlaybackNavigationCoordinator(resolver)
        coordinator.setContext(
            PlaybackNavigationContext(
                backend = MusicSourceConfig.BACKEND_GD_STUDIO,
                platform = "netease",
                currentSongKey = "initial",
                playlist = PlaybackPlaylistNavigation(
                    mode = "playlist",
                    playlistId = 123456L,
                    totalCount = 250,
                    currentPosition = 100,
                ),
            ),
        )

        val outcome = coordinator.navigate(1, PLAYBACK_MODE_SEQUENTIAL, false)

        assertTrue(outcome is PlaybackNavigationOutcome.Playing)
        assertEquals(listOf(101), resolver.loadedPositions)
        assertEquals(101L, resolver.resolvedTracks.single().id)
        assertEquals(listOf(101), resolver.resolvedPlaylistPositions)
        assertEquals(101, (outcome as PlaybackNavigationOutcome.Playing).item.playlistPosition)
    }

    @Test
    fun failedResolutionKeepsTheCurrentTrackAndNextAttemptUnchanged() = runTest {
        val resolver = FakeResolver(failNext = true)
        val coordinator = PlaybackNavigationCoordinator(resolver)
        coordinator.setContext(sourceContext(currentIndex = 0, count = 3))

        val failed = coordinator.navigate(1, PLAYBACK_MODE_SEQUENTIAL, false)
        val retry = coordinator.navigate(1, PLAYBACK_MODE_SEQUENTIAL, false)

        assertTrue(failed is PlaybackNavigationOutcome.Failed)
        assertTrue(retry is PlaybackNavigationOutcome.Failed)
        assertEquals("netease:0", coordinator.currentTarget())
        assertEquals(listOf("netease:1", "netease:1"), resolver.requestedSourceKeys)
    }

    private fun sourceContext(
        currentIndex: Int,
        count: Int,
    ): PlaybackNavigationContext = PlaybackNavigationContext(
        backend = MusicSourceConfig.BACKEND_GD_STUDIO,
        platform = "netease",
        currentSongKey = "netease:$currentIndex",
        sourceCandidates = (0 until count).map(::sourceSong),
    )

    private fun sourceSong(index: Int): FlacSiteSong = FlacSiteSong(
        id = index.toString(),
        platform = "netease",
        title = "Song $index",
        artist = "Artist $index",
        album = "Album",
        sign = "",
        time = "",
        coverUrl = "",
    )

    private class FakeResolver(
        private val failNext: Boolean = false,
    ) : PlaybackNavigationResolver {
        val contexts = mutableListOf<PlaybackNavigationContext>()
        val loadedPositions = mutableListOf<Int>()
        val resolvedTracks = mutableListOf<MusicTrack>()
        val resolvedPlaylistPositions = mutableListOf<Int>()
        val requestedSourceKeys = mutableListOf<String>()

        override suspend fun loadPlaylistTrack(
            context: PlaybackNavigationContext,
            position: Int,
        ): MusicTrack? {
            context.also(contexts::add)
            loadedPositions += position
            return MusicTrack(
                id = position.toLong(),
                title = "Track $position",
                artists = "Artist",
                album = "Album",
                coverUrl = "",
            )
        }

        override suspend fun resolvePlaylistTrack(
            context: PlaybackNavigationContext,
            track: MusicTrack,
            automaticAdvance: Boolean,
            playlistPosition: Int,
        ): Media3PlaybackItem {
            context.also(contexts::add)
            resolvedTracks += track
            resolvedPlaylistPositions += playlistPosition
            return itemFor("netease:${track.id}", playlistPosition)
        }

        override suspend fun resolveSourceCandidate(
            context: PlaybackNavigationContext,
            song: FlacSiteSong,
        ): Media3PlaybackItem {
            context.also(contexts::add)
            val key = playbackSongKey(song)
            requestedSourceKeys += key
            if (failNext) {
                throw PlaybackNavigationFailure("TEST_FAILURE", "test failure")
            }
            return itemFor(key)
        }

        private fun itemFor(
            key: String,
            playlistPosition: Int? = null,
        ): Media3PlaybackItem = Media3PlaybackItem(
            mediaId = key,
            uri = "https://example.invalid/audio",
            sourceKey = key,
            title = key,
            artist = "Artist",
            platform = "netease",
            playlistPosition = playlistPosition,
        )
    }
}
