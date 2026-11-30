package com.wulinlee.musicmeta

/**
 * Validates the protocol and host of an already-parsed download URL.
 *
 * URI parsing and redirect resolution stay with AudioDownloader; this policy
 * contains only the shared HTTP/HTTPS target rule.
 */
internal object AudioDownloadRedirectTargetPolicy {
    private val supportedSchemes = setOf("http", "https")

    fun isSupportedTarget(scheme: String?, host: String?): Boolean =
        scheme?.lowercase() in supportedSchemes && !host.isNullOrBlank()
}
