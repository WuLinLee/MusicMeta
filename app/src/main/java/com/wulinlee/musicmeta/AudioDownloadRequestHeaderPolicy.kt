package com.wulinlee.musicmeta

internal data class AudioDownloadRequestHeaders(
    val cookie: String?,
    val referer: String?,
)

/**
 * Decides whether the current download URL may receive the original Cookie
 * and which Referer value is safe to send. This class performs no networking.
 */
internal object AudioDownloadRequestHeaderPolicy {
    fun resolve(
        currentScheme: String?,
        currentHost: String?,
        cookieHost: String?,
        refererScheme: String,
        refererHost: String,
        cookie: String?,
        originalReferer: String,
    ): AudioDownloadRequestHeaders {
        val sameHttpsHost = currentScheme.equals("https", true) &&
            refererScheme.equals("https", true) &&
            currentHost.equals(cookieHost, ignoreCase = true)
        val safeCookie = if (sameHttpsHost && !cookie.isNullOrBlank()) cookie else null

        val safeReferer = if (refererScheme.lowercase() in setOf("http", "https") && refererHost.isNotBlank()) {
            if (currentHost.equals(refererHost, true)) {
                originalReferer
            } else {
                "$refererScheme://$refererHost/"
            }
        } else {
            null
        }

        return AudioDownloadRequestHeaders(
            cookie = safeCookie,
            referer = safeReferer,
        )
    }
}
