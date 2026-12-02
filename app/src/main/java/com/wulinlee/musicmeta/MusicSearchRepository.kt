package com.wulinlee.musicmeta

import kotlinx.coroutines.withTimeout

/**
 * Search-only contract for the currently selected music-source provider.
 *
 * Lyrics, cover resolution, and download URL resolution deliberately remain separate operations.
 */
interface MusicSearchDataSource {
    suspend fun search(
        keyword: String,
        platform: String,
        cookie: String?,
        userAgent: String,
        backend: String = MusicSourceConfig.BACKEND_FLAC_SITE,
        fallbackKeyword: String? = null,
        forceRefresh: Boolean = false,
        allowSecondaryKeyword: Boolean = true,
    ): List<FlacSiteSong>
}

/** Applies the existing 28-second UI request limit at one testable search boundary. */
internal class MusicSearchRepository(
    private val dataSource: MusicSearchDataSource,
    private val requestTimeoutMillis: Long = DEFAULT_REQUEST_TIMEOUT_MILLIS,
) {
    init {
        require(requestTimeoutMillis > 0L) { "requestTimeoutMillis must be positive." }
    }

    suspend fun search(
        keyword: String,
        platform: String,
        cookie: String?,
        userAgent: String,
        backend: String = MusicSourceConfig.BACKEND_FLAC_SITE,
        fallbackKeyword: String? = null,
        forceRefresh: Boolean = false,
        allowSecondaryKeyword: Boolean = true,
    ): List<FlacSiteSong> = withTimeout(requestTimeoutMillis) {
        dataSource.search(
            keyword = keyword,
            platform = platform,
            cookie = cookie,
            userAgent = userAgent,
            backend = backend,
            fallbackKeyword = fallbackKeyword,
            forceRefresh = forceRefresh,
            allowSecondaryKeyword = allowSecondaryKeyword,
        )
    }

    private companion object {
        const val DEFAULT_REQUEST_TIMEOUT_MILLIS = 28_000L
    }
}
