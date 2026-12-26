package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackQueuePolicyTest {
    @Test
    fun shufflePrefersTracksNotInRecentHistory() {
        val queue = listOf("a", "b", "c", "d")
        assertEquals(
            listOf("d"),
            shuffleCandidates(queue, "c", setOf("a", "b", "c"), { it }),
        )
    }

    @Test
    fun shuffleFallsBackWhenEveryAlternativeWasRecentlyPlayed() {
        val queue = listOf("a", "b", "c")
        assertEquals(
            listOf("a", "b"),
            shuffleCandidates(queue, "c", setOf("a", "b", "c"), { it }),
        )
    }

    @Test
    fun shuffleNeverSelectsTheCurrentTrackWhenAlternativesExist() {
        val queue = listOf("same", "same", "other")
        assertTrue(shuffleCandidates(queue, "same", emptySet(), { it }).all { it != "same" })
    }

    @Test
    fun pagedShuffleAvoidsRecentPositionsAndKnownRecentTrackIds() {
        val candidates = shuffleCandidatePositions(
            totalCount = 6,
            currentIndex = 4,
            recentPositions = setOf(0, 1),
            recentTrackKeys = setOf("playlist:playlist:77:12"),
            trackKeyAt = { position ->
                when (position) {
                    2 -> "playlist:playlist:77:12"
                    else -> "track:$position"
                }
            },
        )
        assertEquals(listOf(3, 5), candidates)
    }

    @Test
    fun pagedShuffleFallsBackWhenAllAlternativePositionsAreRecent() {
        assertEquals(
            listOf(0, 1, 3),
            shuffleCandidatePositions(
                totalCount = 4,
                currentIndex = 2,
                recentPositions = setOf(0, 1, 3),
                recentTrackKeys = emptySet(),
                trackKeyAt = { "track:$it" },
            ),
        )
    }

    @Test
    fun recentHistoryIsBoundedAndMovesRepeatedTracksToNewestPosition() {
        val first = rememberRecentTrackKeys(emptyList(), "source:a", null, null, null, maxEntries = 3)
        val second = rememberRecentTrackKeys(first, "source:b", null, null, null, maxEntries = 3)
        val third = rememberRecentTrackKeys(second, "source:c", null, null, null, maxEntries = 3)
        val fourth = rememberRecentTrackKeys(third, "source:a", null, null, null, maxEntries = 3)
        assertEquals(listOf("source:b", "source:c", "source:a"), fourth)
    }

    @Test
    fun recentHistoryTracksPlaylistIdentityWithoutPersistingIt() {
        assertEquals(
            listOf("source:abc", "playlist:liked:55:99"),
            rememberRecentTrackKeys(emptyList(), "source:abc", "liked", 55L, 99L),
        )
    }


    @Test
    fun previewNavigationKeepsLikedPlaylistWhenUiIsOnDirectSearch() {
        assertEquals(
            "liked",
            previewPlaylistModeForTrack(
                currentPlaylistId = 41L,
                likedPlaylistId = 41L,
                publicPlaylistId = 99L,
                fallbackMode = "search",
            ),
        )
    }

    @Test
    fun previewNavigationKeepsPublicPlaylistWhenUiIsOnDirectSearch() {
        assertEquals(
            "playlist",
            previewPlaylistModeForTrack(
                currentPlaylistId = 99L,
                likedPlaylistId = 41L,
                publicPlaylistId = 99L,
                fallbackMode = "search",
            ),
        )
    }

    @Test
    fun previewNavigationUsesUiModeOnlyWhenSongHasNoKnownPlaylist() {
        assertEquals(
            "search",
            previewPlaylistModeForTrack(
                currentPlaylistId = null,
                likedPlaylistId = 41L,
                publicPlaylistId = 99L,
                fallbackMode = "search",
            ),
        )
    }


    @Test
    fun sourceSearchPreviewKeepsThePlaylistAlreadyBoundToTheSameTrack() {
        assertEquals(
            99L,
            resolvePreviewPlaylistId(
                requestedTrackId = 7L,
                historyTrackId = null,
                historyPlaylistId = null,
                currentTrackId = 7L,
                currentPlaylistId = 99L,
                selectedTrackId = null,
                visiblePlaylistId = null,
            ),
        )
    }

    @Test
    fun newlySelectedPlaylistTrackUsesItsVisiblePlaylistNotThePreviousTrackContext() {
        assertEquals(
            99L,
            resolvePreviewPlaylistId(
                requestedTrackId = 8L,
                historyTrackId = null,
                historyPlaylistId = null,
                currentTrackId = 7L,
                currentPlaylistId = 41L,
                selectedTrackId = 8L,
                visiblePlaylistId = 99L,
            ),
        )
    }

    @Test
    fun restoredPlaybackHistoryTakesPriorityOverTheVisiblePlaylist() {
        assertEquals(
            41L,
            resolvePreviewPlaylistId(
                requestedTrackId = 7L,
                historyTrackId = 7L,
                historyPlaylistId = 41L,
                currentTrackId = 7L,
                currentPlaylistId = 99L,
                selectedTrackId = 7L,
                visiblePlaylistId = 99L,
            ),
        )
    }

    @Test
    fun sourceSearchTrackWithoutPlaylistContextDoesNotInventPlaylistIdentity() {
        assertEquals(
            null,
            resolvePreviewPlaylistId(
                requestedTrackId = 70L,
                historyTrackId = null,
                historyPlaylistId = null,
                currentTrackId = 10L,
                currentPlaylistId = 41L,
                selectedTrackId = null,
                visiblePlaylistId = null,
            ),
        )
    }

    @Test
    fun playedPositionHistoryIsStackBasedAndPreservesRepeatedPlays() {
        val first = rememberPlayedQueuePosition(emptyList(), 0)
        val second = rememberPlayedQueuePosition(first, 2)
        val third = rememberPlayedQueuePosition(second, 0)
        assertEquals(listOf(0, 2, 0), third)

        val (latest, remaining) = popPlayedQueuePosition(third)
        assertEquals(0, latest)
        assertEquals(listOf(0, 2), remaining)
    }

    @Test
    fun playedPositionHistoryIsBounded() {
        val history = (0..70).fold(emptyList<Int>()) { current, position ->
            rememberPlayedQueuePosition(current, position, maxEntries = 4)
        }
        assertEquals(listOf(67, 68, 69, 70), history)
    }

    @Test
    fun snapshotTrackLookupUsesTheOwningPlaylistPageCache() {
        fun track(id: Long) = MusicTrack(id, "歌曲$id", "歌手", "专辑", "", 123_000L, 456_000L)
        fun playlist(id: Long) = PublicPlaylist(
            id = id,
            name = "歌单$id",
            creator = "用户",
            coverUrl = "",
            tracks = listOf(track(1L)),
            totalTrackCount = 300,
        )

        val found = resolveLoadedPlaylistTrack(
            trackId = 250L,
            playlistMode = "playlist",
            playlistId = 77L,
            publicPlaylist = playlist(77L),
            likedPlaylist = playlist(88L),
            pageCache = mapOf("playlist:77:100:3" to listOf(track(250L))),
        )

        assertEquals(250L, found?.id)
    }

    @Test
    fun locateVisibleIndexUsesDisplayedOrderInsteadOfPlaylistOrder() {
        val visible = listOf(3L, 1L, 2L).map { id ->
            MusicTrack(id, "歌曲$id", "歌手", "专辑", "", 123_000L, 456_000L)
        }

        assertEquals(2, playlistVisibleTrackIndex(visible, 2L))
        assertEquals(-1, playlistVisibleTrackIndex(visible, 99L))
        assertEquals(-1, playlistVisibleTrackIndex(visible, null))
    }

}
