package com.wulinlee.musicmeta

import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicSourceProviderAdaptersTest {
    @Test
    fun facadeRoutesSearchToExactlyTheSelectedBuiltInProvider() = runTest {
        val legacy = FakeLegacyOperations()
        val facade = FlacMusicProvider(legacy)

        facade.search(
            keyword = "测试歌曲",
            platform = "netease",
            cookie = "sl-session=private; sl_jwt_session=session",
            userAgent = "test-agent",
            backend = MusicSourceConfig.BACKEND_FLAC_SITE,
        )

        assertEquals(MusicSourceConfig.BACKEND_FLAC_SITE, legacy.lastSearchBackend)
        assertEquals("netease", legacy.lastSearchPlatform)
        assertEquals("sl-session=private; sl_jwt_session=session", legacy.lastSearchCookie)
    }

    @Test
    fun gdStudioAdapterNeverReceivesWebViewCookie() = runTest {
        val legacy = FakeLegacyOperations()
        val provider = GdStudioMusicProvider(legacy)

        provider.search(
            ProviderSearchRequest(
                keyword = "测试歌曲",
                platformId = "joox",
                userAgent = "test-agent",
                session = ProviderSessionContext.optionalWebViewCookie("private-cookie"),
            ),
        )

        assertEquals(MusicSourceConfig.BACKEND_GD_STUDIO, legacy.lastSearchBackend)
        assertEquals("joox", legacy.lastSearchPlatform)
        assertNull(legacy.lastSearchCookie)
    }

    @Test
    fun hiCnAdapterRejectsPlatformsOutsideItsOwnDescriptor() = runTest {
        val legacy = FakeLegacyOperations()
        val provider = HiCnMusicProvider(legacy)

        val error = runCatching {
            provider.search(
                ProviderSearchRequest(
                    keyword = "测试歌曲",
                    platformId = "joox",
                    userAgent = "test-agent",
                ),
            )
        }.exceptionOrNull()

        assertTrue(error is IOException)
        assertNull(legacy.lastSearchBackend)
    }

    @Test
    fun urlResolutionPreservesTheExactProviderAndQualityMapping() = runTest {
        val legacy = FakeLegacyOperations()
        val gd = GdStudioMusicProvider(legacy)
        val song = sampleSong(platform = "gd:netease")

        val resolved = gd.resolveUrl(
            ProviderUrlRequest(
                song = song,
                purpose = ProviderUrlPurpose.PREVIEW,
                quality = ProviderAudioQuality.FLAC,
                userAgent = "test-agent",
            ),
        )

        assertEquals("https://cdn.example/track", resolved.url)
        assertEquals("flac", legacy.lastFormat)
        // The legacy adapter translates FLAC to 999 for GD Studio itself.
        assertEquals("320", legacy.lastBitrateInput)
        assertTrue(legacy.lastResultFromGd)
    }

    @Test
    fun hiCnUrlResolutionKeepsTheOriginalSamePlatformSongAndOptionalCookie() = runTest {
        val legacy = FakeLegacyOperations().apply {
            resultFromGd = false
        }
        val provider = HiCnMusicProvider(legacy)
        val song = sampleSong(platform = "wyy")

        val resolved = provider.resolveUrl(
            ProviderUrlRequest(
                song = song,
                purpose = ProviderUrlPurpose.DOWNLOAD,
                quality = ProviderAudioQuality.MP3_128,
                userAgent = "test-agent",
                session = ProviderSessionContext.optionalWebViewCookie("sl-session=private"),
            ),
        )

        assertEquals("https://cdn.example/track", resolved.url)
        assertSame(song, legacy.lastUrlSong)
        assertEquals("mp3", legacy.lastFormat)
        assertEquals("128", legacy.lastBitrateInput)
        assertFalse(legacy.lastResultFromGd)
        assertEquals("sl-session=private", legacy.lastUrlCookie)
    }

    @Test
    fun adapterFailureDoesNotTriggerAnotherProvider() = runTest {
        val legacy = FakeLegacyOperations().apply { urlFailure = IOException("provider offline") }
        val provider = HiCnMusicProvider(legacy)
        val error = runCatching {
            provider.resolveUrl(
                ProviderUrlRequest(
                    song = sampleSong("kuwo"),
                    purpose = ProviderUrlPurpose.DOWNLOAD,
                    quality = ProviderAudioQuality.MP3_320,
                    userAgent = "test-agent",
                ),
            )
        }.exceptionOrNull()

        assertTrue(error is IOException)
        assertEquals(1, legacy.urlCalls)
    }

    @Test
    fun adapterRejectsAResultTaggedAsComingFromTheOtherProvider() = runTest {
        val legacy = FakeLegacyOperations().apply { resultFromGd = true }
        val provider = HiCnMusicProvider(legacy)
        val error = runCatching {
            provider.resolveUrl(
                ProviderUrlRequest(
                    song = sampleSong("kuwo"),
                    purpose = ProviderUrlPurpose.DOWNLOAD,
                    quality = ProviderAudioQuality.MP3_320,
                    userAgent = "test-agent",
                ),
            )
        }.exceptionOrNull()

        assertTrue(error is IOException)
    }

    @Test
    fun lyricsAndCoverStayOnTheSelectedFacadeBoundary() = runTest {
        val legacy = FakeLegacyOperations().apply {
            lyrics = PreviewLyrics("original", "translation")
            cover = "https://cdn.example/cover.jpg"
        }
        val facade = FlacMusicProvider(legacy)
        val song = sampleSong("wyy")

        assertEquals(legacy.lyrics, facade.fetchLyrics(song, "cookie", "ua"))
        assertEquals(legacy.cover, facade.resolveCoverUrl(song))
        assertEquals("cookie", legacy.lastLyricsCookie)
        assertEquals(song, legacy.lastCoverSong)
    }

    private fun sampleSong(platform: String) = FlacSiteSong(
        id = "track-id",
        platform = platform,
        title = "测试歌曲",
        artist = "测试歌手",
        album = "测试专辑",
        sign = "private-sign",
        time = "1700000000",
        coverUrl = "",
    )

    private class FakeLegacyOperations : LegacyMusicProviderOperations {
        var lastSearchBackend: String? = null
        var lastSearchPlatform: String? = null
        var lastSearchCookie: String? = null
        var lastFormat: String? = null
        var lastBitrateInput: String? = null
        var lastResultFromGd = true
        var resultFromGd = true
        var lastUrlSong: FlacSiteSong? = null
        var lastUrlCookie: String? = null
        var lastLyricsCookie: String? = null
        var lastCoverSong: FlacSiteSong? = null
        var urlFailure: Exception? = null
        var urlCalls = 0
        var lyrics = PreviewLyrics()
        var cover = ""
        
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
            lastSearchBackend = backend
            lastSearchPlatform = platform
            lastSearchCookie = cookie
            return emptyList()
        }

        override suspend fun resolveDownloadUrl(
            song: FlacSiteSong,
            format: String,
            bitrate: String,
            cookie: String?,
            userAgent: String,
        ): String = "https://cdn.example/track"

        override suspend fun resolveDownloadUrlForSource(
            song: FlacSiteSong,
            format: String,
            bitrate: String,
            cookie: String?,
            userAgent: String,
        ): Pair<String, Boolean> {
            urlCalls += 1
            urlFailure?.let { throw it }
            lastUrlSong = song
            lastFormat = format
            lastBitrateInput = bitrate
            lastUrlCookie = cookie
            lastResultFromGd = resultFromGd
            return "https://cdn.example/track" to resultFromGd
        }

        override fun invalidateDownloadUrlForSource(
            song: FlacSiteSong,
            format: String,
            bitrate: String,
        ) = Unit

        override suspend fun fetchLyrics(
            song: FlacSiteSong,
            cookie: String?,
            userAgent: String,
        ): PreviewLyrics {
            lastLyricsCookie = cookie
            return lyrics
        }

        override suspend fun resolveCoverUrl(song: FlacSiteSong): String {
            lastCoverSong = song
            return cover
        }
    }
}
