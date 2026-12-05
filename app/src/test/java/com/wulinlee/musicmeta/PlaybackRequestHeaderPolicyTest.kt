package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackRequestHeaderPolicyTest {
    @Test
    fun sameHostCookieIsPreservedCaseInsensitively() {
        val headers = previewHttpRequestHeaders(
            scheme = "https",
            host = "FLAC.music.hi.cn",
            suppliedHeaders = mapOf(
                "referer" to "https://flac.music.hi.cn/",
                "cookie" to "session=private-cookie",
                "user-agent" to "MusicMeta-Test/1.72",
            ),
        )
        assertEquals("session=private-cookie", headers["Cookie"])
        assertEquals("MusicMeta-Test/1.72", headers["User-Agent"])
        assertEquals("https://flac.music.hi.cn/", headers["Referer"])
        assertTrue(headers["Accept"].orEmpty().startsWith("audio/"))
    }

    @Test
    fun crossHostCookieIsRemovedButSafeHeadersRemain() {
        val headers = previewHttpRequestHeaders(
            scheme = "https",
            host = "cdn.example.net",
            suppliedHeaders = mapOf(
                "User-Agent" to "MusicMeta-Test/1.72",
                "Referer" to "https://flac.music.hi.cn/",
                "Cookie" to "session=private-cookie",
            ),
        )
        assertEquals("MusicMeta-Test/1.72", headers["User-Agent"])
        assertEquals("https://flac.music.hi.cn/", headers["Referer"])
        assertFalse(headers.containsKey("Cookie"))
    }

    @Test
    fun missingOrInvalidRefererNeverForwardsCookie() {
        val noReferer = previewHttpRequestHeaders(
            scheme = "https",
            host = "flac.music.hi.cn",
            suppliedHeaders = mapOf("Cookie" to "session=private-cookie"),
        )
        assertFalse(noReferer.containsKey("Cookie"))
        assertEquals(DEFAULT_PREVIEW_STREAM_USER_AGENT, noReferer["User-Agent"])

        val invalidReferer = previewHttpRequestHeaders(
            scheme = "https",
            host = "flac.music.hi.cn",
            suppliedHeaders = mapOf(
                "Referer" to "not a URL",
                "Cookie" to "session=private-cookie",
            ),
        )
        assertFalse(invalidReferer.containsKey("Cookie"))
    }

    @Test
    fun unsupportedSchemesDoNotProduceHttpHeaders() {
        assertTrue(previewHttpRequestHeaders("content", null, emptyMap()).isEmpty())
        assertTrue(previewHttpRequestHeaders("file", null, emptyMap()).isEmpty())
        assertTrue(previewHttpRequestHeaders("ftp", "example.net", emptyMap()).isEmpty())
        assertTrue(previewHttpRequestHeaders("https", null, emptyMap()).isEmpty())
    }
}
