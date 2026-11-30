package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioDownloadRequestHeaderPolicyTest {
    @Test
    fun sendsCookieAndOriginalRefererOnlyToTheSameHttpsHost() {
        val headers = resolve(
            currentScheme = "https",
            currentHost = "music.example.com",
            cookieHost = "music.example.com",
            refererScheme = "https",
            refererHost = "music.example.com",
            cookie = "session=secret",
            originalReferer = "https://music.example.com/song?id=1",
        )

        assertEquals("session=secret", headers.cookie)
        assertEquals("https://music.example.com/song?id=1", headers.referer)
    }

    @Test
    fun withholdsCookieAndReducesRefererAfterCrossHostRedirect() {
        val headers = resolve(
            currentScheme = "https",
            currentHost = "cdn.example.net",
            cookieHost = "music.example.com",
            refererScheme = "https",
            refererHost = "music.example.com",
            cookie = "session=secret",
            originalReferer = "https://music.example.com/song?id=1",
        )

        assertNull(headers.cookie)
        assertEquals("https://music.example.com/", headers.referer)
    }

    @Test
    fun hostComparisonIsCaseInsensitive() {
        val headers = resolve(
            currentScheme = "HTTPS",
            currentHost = "Music.Example.com",
            cookieHost = "music.example.com",
            refererScheme = "https",
            refererHost = "MUSIC.EXAMPLE.COM",
            cookie = "session=secret",
            originalReferer = "https://MUSIC.EXAMPLE.COM/path",
        )

        assertEquals("session=secret", headers.cookie)
        assertEquals("https://MUSIC.EXAMPLE.COM/path", headers.referer)
    }

    @Test
    fun doesNotSendCookieWhenTheCurrentRequestIsHttp() {
        val headers = resolve(
            currentScheme = "http",
            currentHost = "music.example.com",
            cookieHost = "music.example.com",
            refererScheme = "https",
            refererHost = "music.example.com",
            cookie = "session=secret",
            originalReferer = "https://music.example.com/song",
        )

        assertNull(headers.cookie)
        assertEquals("https://music.example.com/song", headers.referer)
    }

    @Test
    fun preservesHttpRefererForSameHostButNeverForwardsCookie() {
        val headers = resolve(
            currentScheme = "https",
            currentHost = "music.example.com",
            cookieHost = "music.example.com",
            refererScheme = "http",
            refererHost = "music.example.com",
            cookie = "session=secret",
            originalReferer = "http://music.example.com/page",
        )

        assertNull(headers.cookie)
        assertEquals("http://music.example.com/page", headers.referer)
    }

    @Test
    fun omitsBothHeadersWhenRefererUriCouldNotBeParsed() {
        val headers = resolve(
            currentScheme = "https",
            currentHost = "cdn.example.net",
            cookieHost = null,
            refererScheme = "",
            refererHost = "",
            cookie = "session=secret",
            originalReferer = "not a valid URL",
        )

        assertNull(headers.cookie)
        assertNull(headers.referer)
    }

    @Test
    fun ignoresBlankCookieButKeepsReferer() {
        val headers = resolve(
            currentScheme = "https",
            currentHost = "music.example.com",
            cookieHost = "music.example.com",
            refererScheme = "https",
            refererHost = "music.example.com",
            cookie = "  ",
            originalReferer = "https://music.example.com/page",
        )

        assertNull(headers.cookie)
        assertEquals("https://music.example.com/page", headers.referer)
    }

    private fun resolve(
        currentScheme: String?,
        currentHost: String?,
        cookieHost: String?,
        refererScheme: String,
        refererHost: String,
        cookie: String?,
        originalReferer: String,
    ) = AudioDownloadRequestHeaderPolicy.resolve(
        currentScheme = currentScheme,
        currentHost = currentHost,
        cookieHost = cookieHost,
        refererScheme = refererScheme,
        refererHost = refererHost,
        cookie = cookie,
        originalReferer = originalReferer,
    )
}
