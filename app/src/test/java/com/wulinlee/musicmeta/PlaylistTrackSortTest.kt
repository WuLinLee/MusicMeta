package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistTrackSortTest {
    private fun track(id: Long, title: String, addedAtMs: Long = 0L) = MusicTrack(
        id = id,
        title = title,
        artists = "歌手",
        album = "专辑",
        coverUrl = "",
        playlistAddedAtMs = addedAtMs,
    )

    @Test
    fun newestFirstUsesPlaylistAddedTimeAndKeepsUnknownDatesLast() {
        val tracks = listOf(
            track(1, "第一首", 1_000L),
            track(2, "第二首", 3_000L),
            track(3, "日期未知"),
        )

        val sorted = sortPlaylistTracks(tracks, PlaylistTrackSortMode.NEWEST_FIRST)

        assertEquals(listOf(2L, 1L, 3L), sorted.map { it.id })
    }

    @Test
    fun oldestFirstUsesPlaylistAddedTimeAndKeepsUnknownDatesLast() {
        val tracks = listOf(
            track(1, "第一首", 1_000L),
            track(2, "第二首", 3_000L),
            track(3, "日期未知"),
        )

        val sorted = sortPlaylistTracks(tracks, PlaylistTrackSortMode.OLDEST_FIRST)

        assertEquals(listOf(1L, 2L, 3L), sorted.map { it.id })
    }

    @Test
    fun titleSortIsStableAndCaseInsensitive() {
        val tracks = listOf(
            track(1, "Charlie"),
            track(2, "alpha"),
            track(3, "Bravo"),
            track(4, "alpha"),
        )

        val sorted = sortPlaylistTracks(tracks, PlaylistTrackSortMode.TITLE_A_TO_Z)

        assertEquals(listOf(2L, 4L, 3L, 1L), sorted.map { it.id })
    }

    @Test
    fun dateSortPreservesOriginalOrderWhenAllDatesAreUnknown() {
        val tracks = listOf(track(3, "C"), track(1, "A"), track(2, "B"))

        val sorted = sortPlaylistTracks(tracks, PlaylistTrackSortMode.NEWEST_FIRST)

        assertEquals(listOf(3L, 1L, 2L), sorted.map { it.id })
    }

    @Test
    fun sortModesCycleLikeLocalMusic() {
        assertEquals(PlaylistTrackSortMode.OLDEST_FIRST, PlaylistTrackSortMode.NEWEST_FIRST.next())
        assertEquals(PlaylistTrackSortMode.TITLE_A_TO_Z, PlaylistTrackSortMode.OLDEST_FIRST.next())
        assertEquals(PlaylistTrackSortMode.NEWEST_FIRST, PlaylistTrackSortMode.TITLE_A_TO_Z.next())
    }
}
