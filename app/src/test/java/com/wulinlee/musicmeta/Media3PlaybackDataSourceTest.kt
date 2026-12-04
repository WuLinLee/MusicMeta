package com.wulinlee.musicmeta

import androidx.media3.common.MediaItem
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
        assertTrue(isLocalPlaybackUri(Uri.parse("content://media/external/audio/media/42")))
        assertTrue(isLocalPlaybackUri(Uri.parse("file:///storage/emulated/0/Music/song.flac")))
        assertFalse(isLocalPlaybackUri(Uri.parse("https://audio.example.test/song.flac")))
        val item = Media3PlaybackItem(
            mediaId = "local:42",
            uri = "content://media/external/audio/media/42",
            sourceKey = "local:42",
            title = "Local",
            artist = "Artist",
            platform = "local",
        ).toMediaItem()
        val tag = item.localConfiguration?.tag as? Media3RequestTag
        assertTrue(tag?.isLocalMedia == true)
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
