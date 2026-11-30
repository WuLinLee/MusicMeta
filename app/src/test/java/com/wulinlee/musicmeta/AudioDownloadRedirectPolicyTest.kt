package com.wulinlee.musicmeta

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioDownloadRedirectPolicyTest {
    @Test
    fun recognizesOnlyTheExistingRedirectStatusCodes() {
        listOf(300, 301, 302, 303, 307, 308).forEach { statusCode ->
            assertTrue(
                "Expected a redirect status code to be recognized",
                AudioDownloadRedirectPolicy.isRedirectStatusCode(statusCode),
            )
        }
    }

    @Test
    fun doesNotTreatOtherStatusCodesAsRedirects() {
        listOf(200, 204, 299, 304, 305, 306, 400, 404, 500).forEach { statusCode ->
            assertFalse(
                "A non-redirect status code must not be followed",
                AudioDownloadRedirectPolicy.isRedirectStatusCode(statusCode),
            )
        }
    }

    @Test
    fun allowsFiveRedirectsAndRejectsTheNextOne() {
        for (redirectsFollowed in 0 until AudioDownloadRedirectPolicy.maxRedirects) {
            assertFalse(
                "The configured redirect limit must allow the next hop",
                AudioDownloadRedirectPolicy.hasReachedMaximumRedirects(redirectsFollowed),
            )
        }

        assertTrue(
            AudioDownloadRedirectPolicy.hasReachedMaximumRedirects(
                AudioDownloadRedirectPolicy.maxRedirects,
            ),
        )
        assertTrue(
            AudioDownloadRedirectPolicy.hasReachedMaximumRedirects(
                AudioDownloadRedirectPolicy.maxRedirects + 1,
            ),
        )
    }
}
