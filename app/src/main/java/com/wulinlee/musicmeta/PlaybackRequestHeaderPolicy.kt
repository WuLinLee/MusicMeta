package com.wulinlee.musicmeta

import java.net.URI

/** Shared preview-stream values retained by the Media3 playback path. */
internal const val PREVIEW_AUDIO_FORMAT = "mp3"
internal const val PREVIEW_AUDIO_BITRATE = "320"
internal const val MAX_AUTOMATIC_PREVIEW_URL_RETRIES = 1
internal const val DEFAULT_PREVIEW_STREAM_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"

/**
 * Preserves the legacy preview request-header contract for the Media3 DataSource:
 * HTTP(S) only, default User-Agent and Accept, Referer unchanged, and Cookie only
 * when the Referer host matches the current request host.
 */
internal fun previewHttpRequestHeaders(
    scheme: String?,
    host: String?,
    suppliedHeaders: Map<String, String>,
): Map<String, String> {
    if (scheme?.lowercase() !in setOf("http", "https") || host.isNullOrBlank()) return emptyMap()
    fun supplied(name: String): String? =
        suppliedHeaders.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }
            ?.value?.takeIf { it.isNotBlank() }
    val result = linkedMapOf(
        "User-Agent" to (supplied("User-Agent") ?: DEFAULT_PREVIEW_STREAM_USER_AGENT),
        "Accept" to (supplied("Accept") ?: "audio/*,application/octet-stream;q=0.9,*/*;q=0.8"),
    )
    val referer = supplied("Referer")
    if (referer != null) {
        result["Referer"] = referer
        val refererHost = runCatching { URI(referer).host }.getOrNull()
        val cookie = supplied("Cookie")
        if (!cookie.isNullOrBlank() && refererHost.equals(host, ignoreCase = true)) {
            result["Cookie"] = cookie
        }
    }
    return result
}
