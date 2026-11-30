package com.wulinlee.musicmeta

/**
 * Keeps the redirect status-code allowlist and hop limit independent of HTTP IO.
 */
internal object AudioDownloadRedirectPolicy {
    const val maxRedirects = 5

    private val redirectStatusCodes = setOf(300, 301, 302, 303, 307, 308)

    fun isRedirectStatusCode(statusCode: Int): Boolean =
        statusCode in redirectStatusCodes

    fun hasReachedMaximumRedirects(redirectsFollowed: Int): Boolean =
        redirectsFollowed >= maxRedirects
}
