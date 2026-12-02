package com.wulinlee.musicmeta

/**
 * Boundary for resolving a download / preview URL from the exact selected source candidate.
 * The Boolean in the returned Pair indicates whether GD Studio resolved the URL.
 */
interface DownloadUrlDataSource {
    suspend fun resolveDownloadUrlForSource(
        song: FlacSiteSong,
        format: String,
        bitrate: String,
        cookie: String?,
        userAgent: String,
    ): Pair<String, Boolean>

    /** Forget a potentially expired preview URL so the next resolution asks the same provider again. */
    fun invalidateDownloadUrlForSource(
        song: FlacSiteSong,
        format: String,
        bitrate: String,
    ) = Unit
}

/**
 * Keeps UI callers independent from the concrete source provider.
 *
 * Same-provider retry rules, error context, and cancellation remain owned by the data source.
 * This repository deliberately adds no timeout or cross-provider fallback.
 */
internal class DownloadUrlRepository(
    private val dataSource: DownloadUrlDataSource,
) {
    suspend fun resolveDownloadUrl(
        song: FlacSiteSong,
        format: String,
        bitrate: String,
        cookie: String?,
        userAgent: String,
    ): Pair<String, Boolean> = dataSource.resolveDownloadUrlForSource(
        song = song,
        format = format,
        bitrate = bitrate,
        cookie = cookie,
        userAgent = userAgent,
    )

    fun invalidateDownloadUrl(song: FlacSiteSong, format: String, bitrate: String) {
        dataSource.invalidateDownloadUrlForSource(song, format, bitrate)
    }
}
