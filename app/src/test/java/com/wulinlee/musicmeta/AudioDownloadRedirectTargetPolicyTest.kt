package com.wulinlee.musicmeta

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioDownloadRedirectTargetPolicyTest {
    @Test
    fun acceptsHttpAndHttpsTargetsWithHosts() {
        assertTrue(AudioDownloadRedirectTargetPolicy.isSupportedTarget("http", "music.example.com"))
        assertTrue(AudioDownloadRedirectTargetPolicy.isSupportedTarget("https", "cdn.example.net"))
    }

    @Test
    fun comparesSchemesWithoutCaseSensitivity() {
        assertTrue(AudioDownloadRedirectTargetPolicy.isSupportedTarget("HTTP", "music.example.com"))
        assertTrue(AudioDownloadRedirectTargetPolicy.isSupportedTarget("HtTpS", "cdn.example.net"))
    }

    @Test
    fun rejectsNonHttpSchemes() {
        listOf("file", "data", "blob", "ftp", "ws", "wss", "").forEach { scheme ->
            assertFalse(
                "Unexpectedly accepted scheme: $scheme",
                AudioDownloadRedirectTargetPolicy.isSupportedTarget(scheme, "music.example.com"),
            )
        }
    }

    @Test
    fun rejectsMissingOrBlankScheme() {
        assertFalse(AudioDownloadRedirectTargetPolicy.isSupportedTarget(null, "music.example.com"))
        assertFalse(AudioDownloadRedirectTargetPolicy.isSupportedTarget("", "music.example.com"))
        assertFalse(AudioDownloadRedirectTargetPolicy.isSupportedTarget(" ", "music.example.com"))
    }

    @Test
    fun rejectsMissingOrBlankHost() {
        assertFalse(AudioDownloadRedirectTargetPolicy.isSupportedTarget("https", null))
        assertFalse(AudioDownloadRedirectTargetPolicy.isSupportedTarget("https", ""))
        assertFalse(AudioDownloadRedirectTargetPolicy.isSupportedTarget("https", "   "))
    }
}
