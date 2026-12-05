package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PlaylistTrackOrderTest {
    private fun track(id: Long, title: String) = MusicTrack(
        id = id,
        title = title,
        artists = "测试歌手",
        album = "测试专辑",
        coverUrl = "",
    )

    @Test
    fun restoresPlaylistTrackIdsOrderWhenBatchDetailsAreShuffled() {
        val first = track(30L, "第三首")
        val second = track(10L, "第一首")
        val third = track(20L, "第二首")

        val ordered = orderPlaylistTracksByIds(
            orderedIds = listOf(10L, 20L, 30L),
            trackDetails = listOf(first, second, third),
        )

        assertEquals(listOf(10L, 20L, 30L), ordered.map { it.id })
        assertSame(second, ordered[0])
        assertSame(third, ordered[1])
        assertSame(first, ordered[2])
    }

    @Test
    fun preservesRepeatedPlaylistEntriesAndDoesNotShiftAroundMissingDetails() {
        val first = track(10L, "第一首")
        val third = track(30L, "第三首")

        val ordered = orderPlaylistTracksByIds(
            orderedIds = listOf(10L, 20L, 30L, 10L),
            trackDetails = listOf(third, first),
        )

        assertEquals(listOf(10L, 30L, 10L), ordered.map { it.id })
        assertSame(first, ordered[0])
        assertSame(third, ordered[1])
        assertSame(first, ordered[2])
    }
}
