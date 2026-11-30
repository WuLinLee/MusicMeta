package com.wulinlee.musicmeta

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class DownloadUrlRepositoryTest {
    @Test
    fun forwardsSelectedCandidateQualityAndSessionParameters() = runBlocking {
        val song = sampleSong()
        val expected = "https://download.example/track.flac" to true
        val source = FakeDownloadUrlDataSource(result = expected)
        val repository = DownloadUrlRepository(source)

        val result = repository.resolveDownloadUrl(
            song = song,
            format = "flac",
            bitrate = "2000",
            cookie = "selected-session-cookie",
            userAgent = "MusicMeta-Test-Agent",
        )

        assertSame(expected, result)
        assertSame(song, source.receivedSong)
        assertEquals("flac", source.receivedFormat)
        assertEquals("2000", source.receivedBitrate)
        assertEquals("selected-session-cookie", source.receivedCookie)
        assertEquals("MusicMeta-Test-Agent", source.receivedUserAgent)
    }

    @Test
    fun propagatesProviderFailureWithoutChangingItsError() = runBlocking {
        val failure = IllegalStateException("selected source failed")
        val source = FakeDownloadUrlDataSource(failure = failure)
        val repository = DownloadUrlRepository(source)

        var thrown: Throwable? = null
        try {
            repository.resolveDownloadUrl(
                song = sampleSong(),
                format = "mp3",
                bitrate = "320",
                cookie = null,
                userAgent = "MusicMeta-Test-Agent",
            )
        } catch (error: Throwable) {
            thrown = error
        }

        assertSame(failure, thrown)
    }

    @Test
    fun propagatesCoroutineCancellation() = runBlocking {
        val cancellation = CancellationException("cancel URL resolution")
        val source = FakeDownloadUrlDataSource(failure = cancellation)
        val repository = DownloadUrlRepository(source)

        var thrown: Throwable? = null
        try {
            repository.resolveDownloadUrl(
                song = sampleSong(),
                format = "mp3",
                bitrate = "320",
                cookie = null,
                userAgent = "MusicMeta-Test-Agent",
            )
        } catch (error: Throwable) {
            thrown = error
        }

        assertSame(cancellation, thrown)
    }

    private class FakeDownloadUrlDataSource(
        private val result: Pair<String, Boolean> = "" to false,
        private val failure: Throwable? = null,
    ) : DownloadUrlDataSource {
        var receivedSong: FlacSiteSong? = null
        var receivedFormat: String? = null
        var receivedBitrate: String? = null
        var receivedCookie: String? = null
        var receivedUserAgent: String? = null

        override suspend fun resolveDownloadUrlForSource(
            song: FlacSiteSong,
            format: String,
            bitrate: String,
            cookie: String?,
            userAgent: String,
        ): Pair<String, Boolean> {
            receivedSong = song
            receivedFormat = format
            receivedBitrate = bitrate
            receivedCookie = cookie
            receivedUserAgent = userAgent
            failure?.let { throw it }
            return result
        }
    }

    private fun sampleSong() = FlacSiteSong(
        id = "selected-123",
        platform = "gd:netease",
        title = "测试歌曲",
        artist = "测试歌手",
        album = "测试专辑",
        sign = "signature",
        time = "1700000000",
        coverUrl = "",
    )
}
