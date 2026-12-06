package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistContinuousListTest {
    private fun track(id: Long) = MusicTrack(
        id = id,
        title = "歌曲 $id",
        artists = "歌手",
        album = "专辑",
        coverUrl = "",
    )

    private fun playlist(total: Int = 500) = PublicPlaylist(
        id = 123L,
        name = "测试歌单",
        creator = "测试用户",
        coverUrl = "",
        tracks = (1L..100L).map(::track),
        totalTrackCount = total,
    )

    @Test
    fun appendsOnlyContiguousCachedBatches() {
        val cache = mapOf(
            "playlist:123:100:5" to (401L..500L).map(::track),
            "playlist:123:100:2" to (101L..200L).map(::track),
        )

        val result = continuousPlaylistTracks("playlist", playlist(), cache)

        assertEquals((1L..200L).toList(), result.map { it.id })
    }

    @Test
    fun appendsUncachedTailWhenInitialPlaylistResponseIsShort() {
        val shortPlaylist = playlist().copy(tracks = (1L..50L).map(::track))
        val cache = mapOf(
            "playlist:123:100:1" to (1L..100L).map(::track),
            "playlist:123:100:2" to (101L..200L).map(::track),
        )

        val result = continuousPlaylistTracks("playlist", shortPlaylist, cache)

        assertEquals((1L..200L).toList(), result.map { it.id })
    }

    @Test
    fun laterBatchesBecomeVisibleWhenMissingMiddleBatchesArrive() {
        val cache = mapOf(
            "playlist:123:100:2" to (101L..200L).map(::track),
            "playlist:123:100:3" to (201L..300L).map(::track),
            "playlist:123:100:4" to (301L..400L).map(::track),
            "playlist:123:100:5" to (401L..500L).map(::track),
        )

        val result = continuousPlaylistTracks("playlist", playlist(), cache)

        assertEquals((1L..500L).toList(), result.map { it.id })
    }

    @Test
    fun limitsResultsToPlaylistTrackCount() {
        val result = continuousPlaylistTracks(
            mode = "playlist",
            playlist = playlist(total = 150),
            pageCache = mapOf("playlist:123:100:2" to (101L..200L).map(::track)),
        )

        assertEquals((1L..150L).toList(), result.map { it.id })
    }

    @Test
    fun ignoresAnotherPlaylistAndAnotherMode() {
        val result = continuousPlaylistTracks(
            mode = "liked",
            playlist = playlist(),
            pageCache = mapOf(
                "playlist:123:100:2" to (101L..200L).map(::track),
                "liked:999:100:2" to (201L..300L).map(::track),
            ),
        )

        assertEquals((1L..100L).toList(), result.map { it.id })
    }
}
