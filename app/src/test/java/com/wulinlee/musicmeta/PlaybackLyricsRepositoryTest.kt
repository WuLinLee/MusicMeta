package com.wulinlee.musicmeta

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackLyricsRepositoryTest {
    @Test
    fun completeNetEaseLyricsSkipSelectedSourceAndFinalFallback() = runBlocking {
        val dataSource = FakePlaybackLyricsDataSource(
            netEaseResult = PreviewLyrics(
                original = "[00:01.00]网易原文",
                translated = "[00:01.00]网易翻译",
            ),
            sourceFallback = "[00:01.00]LRCLIB 原文",
        )
        val source = FakeSelectedLyricsDataSource(
            result = PreviewLyrics(original = "[00:01.00]音源原文", translated = "[00:01.00]音源翻译"),
        )
        val repository = PlaybackLyricsRepository(dataSource, source)

        val result = repository.resolveStreamLyrics(
            song = sampleSong(),
            nativeNetEaseId = 123L,
            cookie = "selected-cookie",
            userAgent = "MusicMeta-Test-Agent",
        )

        assertEquals("[00:01.00]网易原文", result.original)
        assertEquals("[00:01.00]网易翻译", result.translated)
        assertEquals(1, dataSource.netEaseCalls)
        assertEquals(0, source.calls)
        assertEquals(0, dataSource.sourceFallbackCalls)
        assertEquals(123L, dataSource.receivedNetEaseId)
    }

    @Test
    fun selectedSourceOnlyFillsMissingNetEaseFields() = runBlocking {
        val dataSource = FakePlaybackLyricsDataSource(
            netEaseResult = PreviewLyrics(
                original = "[00:01.00]网易原文",
                translated = "",
            ),
        )
        val source = FakeSelectedLyricsDataSource(
            result = PreviewLyrics(
                original = "[00:01.00]音源原文",
                translated = "[00:01.00]音源翻译",
            ),
        )
        val song = sampleSong()
        val repository = PlaybackLyricsRepository(dataSource, source)

        val result = repository.resolveStreamLyrics(
            song = song,
            nativeNetEaseId = 0L,
            cookie = "cookie",
            userAgent = "MusicMeta-Test-Agent",
        )

        assertEquals("[00:01.00]网易原文", result.original)
        assertEquals("[00:01.00]音源翻译", result.translated)
        assertEquals(1, source.calls)
        assertEquals(song, source.receivedSong)
        assertEquals("cookie", source.receivedCookie)
        assertEquals("MusicMeta-Test-Agent", source.receivedUserAgent)
        assertEquals(0, dataSource.sourceFallbackCalls)
    }

    @Test
    fun finalSourceFallbackSuppliesOriginalOnlyAfterSelectedSourceAttempt() = runBlocking {
        val dataSource = FakePlaybackLyricsDataSource(
            netEaseResult = PreviewLyrics(
                original = "",
                translated = "[00:01.00]网易翻译",
            ),
            sourceFallback = "[00:02.00]LRCLIB 原文",
        )
        val source = FakeSelectedLyricsDataSource(
            result = PreviewLyrics(original = "", translated = "[00:01.00]音源翻译"),
        )
        val repository = PlaybackLyricsRepository(dataSource, source)

        val result = repository.resolveStreamLyrics(
            song = sampleSong(),
            nativeNetEaseId = 0L,
            cookie = null,
            userAgent = "MusicMeta-Test-Agent",
        )

        assertEquals("[00:02.00]LRCLIB 原文", result.original)
        assertEquals("[00:01.00]网易翻译", result.translated)
        assertEquals(1, source.calls)
        assertEquals(1, dataSource.sourceFallbackCalls)
    }

    @Test
    fun failedNetEaseAndSelectedSourceRequestsUseFinalFallback() = runBlocking {
        val dataSource = FakePlaybackLyricsDataSource(
            netEaseFailure = IllegalStateException("NetEase unavailable"),
            sourceFallback = "[00:03.00]LRCLIB 原文",
        )
        val source = FakeSelectedLyricsDataSource(
            failure = IllegalStateException("selected source unavailable"),
        )
        val repository = PlaybackLyricsRepository(dataSource, source)

        val result = repository.resolveStreamLyrics(
            song = sampleSong(),
            nativeNetEaseId = 0L,
            cookie = null,
            userAgent = "MusicMeta-Test-Agent",
        )

        assertEquals("[00:03.00]LRCLIB 原文", result.original)
        assertEquals("", result.translated)
        assertEquals(1, source.calls)
        assertEquals(1, dataSource.sourceFallbackCalls)
    }

    private class FakePlaybackLyricsDataSource(
        private val netEaseResult: PreviewLyrics = PreviewLyrics(),
        private val sourceFallback: String = "",
        private val netEaseFailure: Exception? = null,
    ) : PlaybackLyricsDataSource {
        var netEaseCalls = 0
        var sourceFallbackCalls = 0
        var receivedNetEaseId = -1L

        override suspend fun resolveNetEaseLyrics(
            title: String,
            artist: String,
            album: String,
            durationMs: Long,
            neteaseId: Long,
        ): PreviewLyrics {
            netEaseCalls += 1
            receivedNetEaseId = neteaseId
            netEaseFailure?.let { throw it }
            return netEaseResult
        }

        override suspend fun resolveSourceLyrics(song: FlacSiteSong): String {
            sourceFallbackCalls += 1
            return sourceFallback
        }
    }

    private class FakeSelectedLyricsDataSource(
        private val result: PreviewLyrics = PreviewLyrics(),
        private val failure: Exception? = null,
    ) : SourceLyricsDataSource {
        var calls = 0
        var receivedSong: FlacSiteSong? = null
        var receivedCookie: String? = null
        var receivedUserAgent: String? = null

        override suspend fun fetchLyrics(
            song: FlacSiteSong,
            cookie: String?,
            userAgent: String,
        ): PreviewLyrics {
            calls += 1
            receivedSong = song
            receivedCookie = cookie
            receivedUserAgent = userAgent
            failure?.let { throw it }
            return result
        }
    }

    private fun sampleSong() = FlacSiteSong(
        id = "source-123",
        platform = "gd:netease",
        title = "测试歌曲",
        artist = "测试歌手",
        album = "测试专辑",
        sign = "signature",
        time = "1700000000",
        coverUrl = "https://example.com/source-cover.jpg",
    )
}
