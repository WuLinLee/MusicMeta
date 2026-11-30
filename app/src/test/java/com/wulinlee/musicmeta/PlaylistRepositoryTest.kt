package com.wulinlee.musicmeta

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistRepositoryTest {
    @Test
    fun forwardsInputAndPaginationArgumentsToDataSource() = runBlocking {
        var receivedInput: String? = null
        var receivedLikedByUserId: Boolean? = null
        var receivedOffset: Int? = null
        var receivedLimit: Int? = null
        val expected = PublicPlaylist(
            id = 123L,
            name = "测试歌单",
            creator = "测试用户",
            coverUrl = "",
            tracks = listOf(
                MusicTrack(
                    id = 456L,
                    title = "测试歌曲",
                    artists = "测试歌手",
                    album = "测试专辑",
                    coverUrl = "",
                ),
            ),
            totalTrackCount = 250,
            nextOffset = 150,
        )
        val source = object : PlaylistDataSource {
            override suspend fun load(
                input: String,
                likedByUserId: Boolean,
                offset: Int,
                limit: Int,
            ): PublicPlaylist {
                receivedInput = input
                receivedLikedByUserId = likedByUserId
                receivedOffset = offset
                receivedLimit = limit
                return expected
            }
        }

        val result = PlaylistRepository(source, requestTimeoutMillis = 1_000L).load(
            input = " 123 ",
            likedByUserId = true,
            offset = 100,
            limit = 50,
        )

        assertSame(expected, result)
        assertEquals(" 123 ", receivedInput)
        assertEquals(true, receivedLikedByUserId)
        assertEquals(100, receivedOffset)
        assertEquals(50, receivedLimit)
    }

    @Test
    fun cancelsDataSourceWhenRequestTimeoutIsReached() = runBlocking {
        var sourceWasCancelled = false
        val source = object : PlaylistDataSource {
            override suspend fun load(
                input: String,
                likedByUserId: Boolean,
                offset: Int,
                limit: Int,
            ): PublicPlaylist {
                try {
                    awaitCancellation()
                } finally {
                    sourceWasCancelled = true
                }
            }
        }

        var timeoutThrown = false
        try {
            PlaylistRepository(source, requestTimeoutMillis = 25L).load("123")
        } catch (_: TimeoutCancellationException) {
            timeoutThrown = true
        }

        assertTrue("Repository should enforce its request timeout.", timeoutThrown)
        assertTrue("Timeout should cancel the active data-source request.", sourceWasCancelled)
    }
}
