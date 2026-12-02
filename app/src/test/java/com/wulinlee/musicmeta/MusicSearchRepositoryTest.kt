package com.wulinlee.musicmeta

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicSearchRepositoryTest {
    @Test
    fun forwardsSelectedSourceAndSearchArgumentsWithoutChangingResults() = runBlocking {
        var receivedKeyword: String? = null
        var receivedPlatform: String? = null
        var receivedCookie: String? = null
        var receivedUserAgent: String? = null
        var receivedBackend: String? = null
        var receivedFallbackKeyword: String? = null
        var receivedForceRefresh: Boolean? = null
        var receivedAllowSecondaryKeyword: Boolean? = null
        val expected = listOf(
            FlacSiteSong(
                id = "track-123",
                platform = "gd:netease",
                title = "测试歌曲",
                artist = "测试歌手",
                album = "测试专辑",
                sign = "signature",
                time = "1700000000",
                coverUrl = "https://example.com/cover.jpg",
            ),
        )
        val source = object : MusicSearchDataSource {
            override suspend fun search(
                keyword: String,
                platform: String,
                cookie: String?,
                userAgent: String,
                backend: String,
                fallbackKeyword: String?,
                forceRefresh: Boolean,
                allowSecondaryKeyword: Boolean,
            ): List<FlacSiteSong> {
                receivedKeyword = keyword
                receivedPlatform = platform
                receivedCookie = cookie
                receivedUserAgent = userAgent
                receivedBackend = backend
                receivedFallbackKeyword = fallbackKeyword
                receivedForceRefresh = forceRefresh
                receivedAllowSecondaryKeyword = allowSecondaryKeyword
                return expected
            }
        }

        val result = MusicSearchRepository(source, requestTimeoutMillis = 1_000L).search(
            keyword = " 测试歌手 测试歌曲 ",
            platform = "netease",
            cookie = "verification_cookie=example",
            userAgent = "MusicMeta-Test-Agent",
            backend = MusicSourceConfig.BACKEND_GD_STUDIO,
            fallbackKeyword = "测试歌曲",
            forceRefresh = true,
            allowSecondaryKeyword = false,
        )

        assertSame(expected, result)
        assertEquals(" 测试歌手 测试歌曲 ", receivedKeyword)
        assertEquals("netease", receivedPlatform)
        assertEquals("verification_cookie=example", receivedCookie)
        assertEquals("MusicMeta-Test-Agent", receivedUserAgent)
        assertEquals(MusicSourceConfig.BACKEND_GD_STUDIO, receivedBackend)
        assertEquals("测试歌曲", receivedFallbackKeyword)
        assertEquals(true, receivedForceRefresh)
        assertEquals(false, receivedAllowSecondaryKeyword)
    }

    @Test
    fun cancelsActiveProviderSearchWhenRequestTimeoutIsReached() = runBlocking {
        var sourceWasCancelled = false
        val source = object : MusicSearchDataSource {
            override suspend fun search(
                keyword: String,
                platform: String,
                cookie: String?,
                userAgent: String,
                backend: String,
                fallbackKeyword: String?,
                forceRefresh: Boolean,
                allowSecondaryKeyword: Boolean,
            ): List<FlacSiteSong> {
                try {
                    awaitCancellation()
                } finally {
                    sourceWasCancelled = true
                }
            }
        }

        var timeoutThrown = false
        try {
            MusicSearchRepository(source, requestTimeoutMillis = 25L).search(
                keyword = "测试歌曲",
                platform = "netease",
                cookie = null,
                userAgent = "MusicMeta-Test-Agent",
            )
        } catch (_: TimeoutCancellationException) {
            timeoutThrown = true
        }

        assertTrue("Repository should enforce the existing search timeout.", timeoutThrown)
        assertTrue("Timeout should cancel the active provider request.", sourceWasCancelled)
    }
}
