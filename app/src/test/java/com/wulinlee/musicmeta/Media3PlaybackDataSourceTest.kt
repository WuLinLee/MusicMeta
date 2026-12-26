package com.wulinlee.musicmeta

import android.net.Uri
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Media3PlaybackDataSourceTest {
    @Test
    fun media3HeadersKeepExistingSameHostCookiePolicy() {
        val sameHost = media3RequestHeaders(
            "https",
            "music.example",
            mapOf(
                "User-Agent" to "MusicMetaTest/1.0",
                "Referer" to "https://music.example/page",
                "Cookie" to "session=abc",
            ),
        )
        assertEquals("MusicMetaTest/1.0", sameHost["User-Agent"])
        assertEquals("https://music.example/page", sameHost["Referer"])
        assertEquals("session=abc", sameHost["Cookie"])

        val crossHost = media3RequestHeaders(
            "https",
            "cdn.example",
            mapOf(
                "Referer" to "https://music.example/page",
                "Cookie" to "session=abc",
            ),
        )
        assertFalse(crossHost.containsKey("Cookie"))
        assertEquals("https://music.example/page", crossHost["Referer"])
        assertTrue(crossHost["User-Agent"].orEmpty().isNotBlank())
    }

    @Test
    fun media3HeadersRejectInvalidSchemesAndCookieWithoutMatchingReferer() {
        assertTrue(media3RequestHeaders("content", null, mapOf("Cookie" to "x=1")).isEmpty())
        val headers = media3RequestHeaders(
            "https",
            "music.example",
            mapOf("Cookie" to "x=1", "User-Agent" to "UA"),
        )
        assertFalse(headers.containsKey("Cookie"))
        assertEquals("UA", headers["User-Agent"])
    }

    @Test
    fun crossHostRedirectDoesNotForwardRefererScopedCookie() {
        val origin = MockWebServer()
        val destination = MockWebServer()
        origin.start()
        destination.start()
        try {
            destination.enqueue(MockResponse().setResponseCode(200).setBody("audio"))
            val destinationUrl = destination.url("/stream").toString()
                .replace("localhost", "127.0.0.1")
            origin.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .addHeader("Location", destinationUrl),
            )
            val initialUrl = origin.url("/listen").toString()
            val client = OkHttpClient.Builder()
                .addNetworkInterceptor(SameOriginCookieNetworkInterceptor())
                .build()
            val request = Request.Builder()
                .url(initialUrl)
                .header("Referer", initialUrl)
                .header("Cookie", "session=private")
                .build()
            client.newCall(request).execute().use { response ->
                assertEquals(200, response.code)
            }
            val firstHop = origin.takeRequest()
            val secondHop = destination.takeRequest()
            assertEquals("session=private", firstHop.getHeader("Cookie"))
            assertNull(secondHop.getHeader("Cookie"))
            assertEquals(initialUrl, secondHop.getHeader("Referer"))
        } finally {
            origin.shutdown()
            destination.shutdown()
        }
    }

    @Test
    fun classifiesForbiddenMissingAndUnavailableResponses() {
        assertEquals(
            Media3PlaybackFailureKind.HTTP_FORBIDDEN,
            classifyMedia3PlaybackFailure(httpStatus = 403).kind,
        )
        assertEquals(
            Media3PlaybackFailureKind.HTTP_NOT_FOUND,
            classifyMedia3PlaybackFailure(httpStatus = 404).kind,
        )
        assertEquals(
            Media3PlaybackFailureKind.HTTP_UNAVAILABLE,
            classifyMedia3PlaybackFailure(httpStatus = 503).kind,
        )
    }

    @Test
    fun recognizesNonAudioResponsesButAllowsOctetStream() {
        assertEquals(
            Media3PlaybackFailureKind.NON_AUDIO_RESPONSE,
            classifyMedia3PlaybackFailure(contentType = "text/html; charset=utf-8").kind,
        )
        assertEquals(
            Media3PlaybackFailureKind.NON_AUDIO_RESPONSE,
            classifyMedia3PlaybackFailure(contentType = "application/json").kind,
        )
        assertEquals(
            Media3PlaybackFailureKind.UNKNOWN,
            classifyMedia3PlaybackFailure(contentType = "application/octet-stream").kind,
        )
        assertEquals(
            Media3PlaybackFailureKind.UNKNOWN,
            classifyMedia3PlaybackFailure(contentType = "audio/flac").kind,
        )
    }

    @Test
    fun retryIsLimitedToOneRemoteNetworkFailure() {
        val network = classifyMedia3PlaybackFailure(isNetworkFailure = true)
        assertTrue(shouldRetryMedia3OnlineStream(network, isLocalMedia = false, retryCount = 0))
        assertFalse(shouldRetryMedia3OnlineStream(network, isLocalMedia = false, retryCount = 1))
        assertFalse(shouldRetryMedia3OnlineStream(network, isLocalMedia = true, retryCount = 0))
        assertFalse(
            shouldRetryMedia3OnlineStream(
                classifyMedia3PlaybackFailure(httpStatus = 403),
                isLocalMedia = false,
                retryCount = 0,
            ),
        )
    }

    @Test
    fun localContentAndFileUrisAreSeparatedFromHttpStreams() {
        assertTrue(isLocalPlaybackUri("content://media/external/audio/media/42"))
        assertTrue(isLocalPlaybackUri("file:///storage/emulated/0/Music/song.flac"))
        assertTrue(isLocalPlaybackUri("CONTENT://provider/document/1"))
        assertFalse(isLocalPlaybackUri("https://audio.example.test/song.flac"))
        assertFalse(isLocalPlaybackUri("not a valid URI"))
        assertEquals(LocalMediaDataSourceKind.CONTENT_URI, localMediaDataSourceKind("content://media/external/audio/media/42"))
        assertEquals(LocalMediaDataSourceKind.FILE_URI, localMediaDataSourceKind("file:///storage/emulated/0/Music/song.flac"))
        assertNull(localMediaDataSourceKind("https://audio.example.test/song.flac"))
    }

    @Test
    fun localUrisWithUnicodeSpacesBracketsAndHashAreNormalizedSafely() {
        val content = "content://provider/document/primary:音乐/播放 列表/[精选] #1.flac"
        val file = "file:///storage/emulated/0/Music/中文 歌曲/[Live] #1.flac"
        assertTrue(isLocalPlaybackUri(content))
        assertTrue(isLocalPlaybackUri(file))
        assertEquals(
            "content://provider/document/primary:%E9%9F%B3%E4%B9%90/%E6%92%AD%E6%94%BE%20%E5%88%97%E8%A1%A8/%5B%E7%B2%BE%E9%80%89%5D%20%231.flac",
            normalizePlaybackUri(content),
        )
        assertEquals(
            "file:///storage/emulated/0/Music/%E4%B8%AD%E6%96%87%20%E6%AD%8C%E6%9B%B2/%5BLive%5D%20%231.flac",
            normalizePlaybackUri(file),
        )
    }

    @Test
    fun bareAbsoluteLocalPathIsNormalizedToFileUri() {
        val path = "/storage/emulated/0/Music/中文 歌曲/[精选] #1.flac"
        val normalized = normalizePlaybackUri(path)
        assertTrue(normalized.orEmpty().startsWith("file:"))
        assertTrue(isLocalPlaybackUri(path))
    }

    @Test
    fun localUriPolicyRejectsOpaqueUrisInvalidNetworkHostsAndUnknownSchemes() {
        assertEquals(null, normalizePlaybackUri("content:opaque-document"))
        assertEquals(null, normalizePlaybackUri("file:relative/song.mp3"))
        assertEquals(null, normalizePlaybackUri("https:///missing-host/song.mp3"))
        assertEquals(null, normalizePlaybackUri("javascript:alert(1)"))
        assertEquals("https://cdn.example.test/audio.flac", normalizePlaybackUri("https://cdn.example.test/audio.flac"))
    }

    @Test
    fun localPlaybackErrorsExplainPermissionAndMissingFileCauses() {
        assertTrue(localMediaPlaybackFailureSummary(SecurityException("denied")).contains("权限已失效"))
        assertTrue(localMediaPlaybackFailureSummary(java.io.FileNotFoundException("missing")).contains("文件不存在"))
    }

    @Test
    fun mediaItemPublishesTheResolvedArtworkUriInMediaMetadata() {
        val artwork = "https://cdn.example.test/covers/track.jpg"
        val item = Media3PlaybackItem(
            mediaId = "wyy:123",
            uri = "https://audio.example.test/track.flac",
            sourceKey = "wyy:123",
            title = "Track",
            artist = "Artist",
            coverUrl = artwork,
            platform = "wyy",
        ).toMediaItem()

        assertEquals(Uri.parse(artwork), item.mediaMetadata.artworkUri)
        assertEquals("Track", item.mediaMetadata.title.toString())
    }

    @Test
    fun mediaItemPublishesPlaylistPositionForLocateWithoutLeakingOtherState() {
        val item = Media3PlaybackItem(
            mediaId = "wyy:123",
            uri = "https://audio.example.test/track.flac",
            sourceKey = "wyy:123",
            title = "Track",
            artist = "Artist",
            platform = "wyy",
            playlistMode = "playlist",
            playlistId = 77L,
            trackId = 250L,
            playlistPosition = 249,
        ).toMediaItem()
        val extras = item.mediaMetadata.extras

        assertEquals("playlist", extras?.getString(EXTRA_METADATA_PLAYLIST_MODE))
        assertEquals(77L, extras?.getLong(EXTRA_METADATA_PLAYLIST_ID))
        assertEquals(250L, extras?.getLong(EXTRA_METADATA_TRACK_ID))
        assertEquals(249, extras?.getInt(EXTRA_METADATA_PLAYLIST_POSITION))

        val withoutPosition = Media3PlaybackItem(
            mediaId = "wyy:124",
            uri = "https://audio.example.test/track-2.flac",
            sourceKey = "wyy:124",
            title = "Track 2",
            artist = "Artist",
            platform = "wyy",
        ).toMediaItem()
        assertFalse(withoutPosition.mediaMetadata.extras!!.containsKey(EXTRA_METADATA_PLAYLIST_POSITION))
    }

    @Test
    fun retryAllowsTransientHttpServerErrorsButRejectsAuthRateLimitAndPolicyErrors() {
        listOf(500, 502, 503, 504).forEach { status ->
            assertTrue(
                shouldRetryMedia3OnlineStream(
                    classifyMedia3PlaybackFailure(httpStatus = status),
                    isLocalMedia = false,
                    retryCount = 0,
                ),
            )
        }
        listOf(401, 429, 468).forEach { status ->
            assertFalse(
                shouldRetryMedia3OnlineStream(
                    classifyMedia3PlaybackFailure(httpStatus = status),
                    isLocalMedia = false,
                    retryCount = 0,
                ),
            )
        }
    }

}
