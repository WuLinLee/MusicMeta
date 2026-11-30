package com.wulinlee.musicmeta

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadMetadataRepositoryTest {
    @Test
    fun selectedSourceOriginalWinsAndMissingTranslationFallsBackToMetadata() = runBlocking {
        val cover = byteArrayOf(1, 2, 3)
        val metadata = sampleAssets(coverBytes = cover)
        val candidate = sampleSong()
        val track = sampleTrack()
        val calls = mutableListOf<String>()
        val assetsSource = FakeTrackAssetsDataSource(calls = calls, result = metadata)
        val lyricsSource = FakeSourceLyricsDataSource(
            calls = calls,
            result = PreviewLyrics(original = "[00:01.00]来源原文", translated = ""),
        )
        val repository = DownloadMetadataRepository(
            trackAssetsDataSource = assetsSource,
            sourceLyricsDataSource = lyricsSource,
        )

        val generalResult = repository.fetchGeneralAssets(track)
        assertNull(generalResult.metadataError)
        val result = repository.mergeSelectedSourceLyrics(
            metadataAssets = generalResult.assets,
            sourceSong = candidate,
            cookie = "selected-cookie",
            userAgent = "MusicMeta-Test-Agent",
        )

        assertEquals(listOf("metadata", "source-lyrics"), calls)
        assertSame(track, assetsSource.receivedTrack)
        assertSame(candidate, lyricsSource.receivedSong)
        assertEquals("selected-cookie", lyricsSource.receivedCookie)
        assertEquals("MusicMeta-Test-Agent", lyricsSource.receivedUserAgent)
        assertSame(cover, result.coverBytes)
        assertEquals("[00:01.00]来源原文", result.originalLyrics)
        assertEquals("[00:01.00]通用翻译", result.translatedLyrics)
        assertEquals(
            LrcMerger.merge("[00:01.00]来源原文", "[00:01.00]通用翻译"),
            result.bilingualLyrics,
        )
        assertEquals("romanization", result.romanizationLyrics)
        assertEquals("word-by-word", result.wordByWordLyrics)
    }

    @Test
    fun blankSourceOriginalKeepsAllGeneralMetadataLyrics() = runBlocking {
        val metadata = sampleAssets()
        val calls = mutableListOf<String>()
        val repository = DownloadMetadataRepository(
            trackAssetsDataSource = FakeTrackAssetsDataSource(calls = calls, result = metadata),
            sourceLyricsDataSource = FakeSourceLyricsDataSource(
                calls = calls,
                result = PreviewLyrics(original = "", translated = "[00:01.00]仅有音源翻译"),
            ),
        )

        val generalResult = repository.fetchGeneralAssets(sampleTrack())
        val result = repository.mergeSelectedSourceLyrics(
            metadataAssets = generalResult.assets,
            sourceSong = sampleSong(),
            cookie = null,
            userAgent = "MusicMeta-Test-Agent",
        )

        assertSame(metadata, result)
        assertEquals("[00:01.00]通用原文", result.originalLyrics)
        assertEquals("[00:01.00]通用翻译", result.translatedLyrics)
            }

    @Test
    fun metadataFailureIsReturnedAndSelectedSourceLyricsCanStillBeUsed() = runBlocking {
        val failure = IllegalStateException("metadata unavailable")
        val calls = mutableListOf<String>()
        val repository = DownloadMetadataRepository(
            trackAssetsDataSource = FakeTrackAssetsDataSource(calls = calls, result = sampleAssets(coverBytes = null), failure = failure),
            sourceLyricsDataSource = FakeSourceLyricsDataSource(
                calls = calls,
                result = PreviewLyrics(original = "[00:02.00]来源原文", translated = "[00:02.00]来源翻译"),
            ),
        )

        val generalResult = repository.fetchGeneralAssets(sampleTrack())
        assertSame(failure, generalResult.metadataError)
        assertTrue(generalResult.assets.coverBytes == null)
        val result = repository.mergeSelectedSourceLyrics(
            metadataAssets = generalResult.assets,
            sourceSong = sampleSong(),
            cookie = "cookie",
            userAgent = "MusicMeta-Test-Agent",
        )
        assertEquals(listOf("metadata", "source-lyrics"), calls)
        assertEquals("[00:02.00]来源原文", result.originalLyrics)
        assertEquals("[00:02.00]来源翻译", result.translatedLyrics)
        assertNull(result.coverBytes)
        assertNull(result.coverMimeType)
    }

    @Test
    fun sourceLyricsFailureKeepsGeneralMetadataAndDoesNotBecomeMetadataError() = runBlocking {
        val metadata = sampleAssets()
        val sourceFailure = IllegalStateException("source lyrics unavailable")
        val calls = mutableListOf<String>()
        val repository = DownloadMetadataRepository(
            trackAssetsDataSource = FakeTrackAssetsDataSource(calls = calls, result = metadata),
            sourceLyricsDataSource = FakeSourceLyricsDataSource(calls = calls, failure = sourceFailure),
        )

        val generalResult = repository.fetchGeneralAssets(sampleTrack())
        val result = repository.mergeSelectedSourceLyrics(
            metadataAssets = generalResult.assets,
            sourceSong = sampleSong(),
            cookie = null,
            userAgent = "MusicMeta-Test-Agent",
        )

        assertSame(metadata, result)
        assertEquals(listOf("metadata", "source-lyrics"), calls)
    }

    @Test
    fun missingSelectedSourceSkipsSourceLyricsLookup() = runBlocking {
        val metadata = sampleAssets()
        val calls = mutableListOf<String>()
        val repository = DownloadMetadataRepository(
            trackAssetsDataSource = FakeTrackAssetsDataSource(calls = calls, result = metadata),
            sourceLyricsDataSource = FakeSourceLyricsDataSource(calls = calls),
        )

        val generalResult = repository.fetchGeneralAssets(sampleTrack())
        val result = repository.mergeSelectedSourceLyrics(
            metadataAssets = generalResult.assets,
            sourceSong = null,
            cookie = null,
            userAgent = "MusicMeta-Test-Agent",
        )

        assertSame(metadata, result)
        assertEquals(listOf("metadata"), calls)
    }


    @Test
    fun metadataFetchCancellationIsRethrownInsteadOfBeingTreatedAsMissingAssets() = runBlocking {
        val repository = DownloadMetadataRepository(
            trackAssetsDataSource = object : TrackAssetsDataSource {
                override suspend fun fetchAssets(track: MusicTrack): TrackAssets {
                    throw kotlinx.coroutines.CancellationException("metadata cancelled")
                }
            },
            sourceLyricsDataSource = FakeSourceLyricsDataSource(calls = mutableListOf()),
        )

        val thrown = runCatching { repository.fetchGeneralAssets(sampleTrack()) }.exceptionOrNull()

        assertTrue(thrown is kotlinx.coroutines.CancellationException)
    }

    @Test
    fun selectedSourceLyricsCancellationIsRethrownInsteadOfFallingBackSilently() = runBlocking {
        val repository = DownloadMetadataRepository(
            trackAssetsDataSource = FakeTrackAssetsDataSource(calls = mutableListOf(), result = sampleAssets()),
            sourceLyricsDataSource = object : SourceLyricsDataSource {
                override suspend fun fetchLyrics(
                    song: FlacSiteSong,
                    cookie: String?,
                    userAgent: String,
                ): PreviewLyrics {
                    throw kotlinx.coroutines.CancellationException("source lyrics cancelled")
                }
            },
        )
        val assets = repository.fetchGeneralAssets(sampleTrack()).assets

        val thrown = runCatching {
            repository.mergeSelectedSourceLyrics(
                metadataAssets = assets,
                sourceSong = sampleSong(),
                cookie = null,
                userAgent = "MusicMeta-Test-Agent",
            )
        }.exceptionOrNull()

        assertTrue(thrown is kotlinx.coroutines.CancellationException)
    }

    private class FakeTrackAssetsDataSource(
        private val calls: MutableList<String>,
        private val result: TrackAssets,
        private val failure: Exception? = null,
    ) : TrackAssetsDataSource {
        var receivedTrack: MusicTrack? = null

        override suspend fun fetchAssets(track: MusicTrack): TrackAssets {
            receivedTrack = track
            calls += "metadata"
            failure?.let { throw it }
            return result
        }
    }

    private class FakeSourceLyricsDataSource(
        private val calls: MutableList<String>,
        private val result: PreviewLyrics = PreviewLyrics(),
        private val failure: Exception? = null,
    ) : SourceLyricsDataSource {
        var receivedSong: FlacSiteSong? = null
        var receivedCookie: String? = null
        var receivedUserAgent: String? = null

        override suspend fun fetchLyrics(
            song: FlacSiteSong,
            cookie: String?,
            userAgent: String,
        ): PreviewLyrics {
            receivedSong = song
            receivedCookie = cookie
            receivedUserAgent = userAgent
            calls += "source-lyrics"
            failure?.let { throw it }
            return result
        }
    }

    private companion object {
        fun sampleTrack() = MusicTrack(
            id = 123L,
            title = "测试歌曲",
            artists = "测试歌手",
            album = "测试专辑",
            coverUrl = "https://example.com/track-cover.jpg",
        )

        fun sampleSong() = FlacSiteSong(
            id = "source-123",
            platform = "gd:netease",
            title = "测试歌曲",
            artist = "测试歌手",
            album = "测试专辑",
            sign = "signature",
            time = "1700000000",
            coverUrl = "https://example.com/source-cover.jpg",
        )

        fun sampleAssets(coverBytes: ByteArray? = byteArrayOf(4, 5, 6)) = TrackAssets(
            coverBytes = coverBytes,
            coverMimeType = "image/jpeg",
            originalLyrics = "[00:01.00]通用原文",
            translatedLyrics = "[00:01.00]通用翻译",
            bilingualLyrics = "[00:01.00]通用双语",
            romanizationLyrics = "romanization",
            wordByWordLyrics = "word-by-word",
            wordByWordTranslatedLyrics = "word-by-word-translation",
        )
    }
}
