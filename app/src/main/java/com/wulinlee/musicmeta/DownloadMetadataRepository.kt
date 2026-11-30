package com.wulinlee.musicmeta

/**
 * Loads the general cover / lyric assets for a matched playlist track.
 */
interface TrackAssetsDataSource {
    suspend fun fetchAssets(track: MusicTrack): TrackAssets
}

/** Loads lyrics from the exact candidate selected by the user. */
interface SourceLyricsDataSource {
    suspend fun fetchLyrics(
        song: FlacSiteSong,
        cookie: String?,
        userAgent: String,
    ): PreviewLyrics
}

internal data class DownloadMetadataResult(
    val assets: TrackAssets,
    val metadataError: Exception?,
)

/**
 * Combines general metadata assets with lyrics from the selected source.
 *
 * The selected source's original lyrics take precedence only when they are non-blank. A missing
 * selected-source translation falls back to the general metadata translation. If general
 * metadata retrieval fails, the download can still proceed with source lyrics and no cover.
 */
internal class DownloadMetadataRepository(
    private val trackAssetsDataSource: TrackAssetsDataSource,
    private val sourceLyricsDataSource: SourceLyricsDataSource,
) {
    suspend fun resolveDownloadAssets(
        track: MusicTrack,
        sourceSong: FlacSiteSong?,
        cookie: String?,
        userAgent: String,
    ): DownloadMetadataResult {
        var metadataError: Exception? = null
        val metadataAssets = try {
            trackAssetsDataSource.fetchAssets(track)
        } catch (error: Exception) {
            // Preserve the current download behavior: metadata failures are reported, but do not
            // prevent audio saving or a best-effort attempt to retrieve lyrics from the selected source.
            metadataError = error
            emptyTrackAssets()
        }

        val sourceLyrics = sourceSong?.let { candidate ->
            runCatching {
                sourceLyricsDataSource.fetchLyrics(
                    song = candidate,
                    cookie = cookie,
                    userAgent = userAgent,
                )
            }.getOrDefault(PreviewLyrics())
        } ?: PreviewLyrics()

        val sourceTranslation = sourceLyrics.translated.ifBlank { metadataAssets.translatedLyrics }
        val resolvedAssets = if (sourceLyrics.original.isNotBlank()) {
            metadataAssets.copy(
                originalLyrics = sourceLyrics.original,
                translatedLyrics = sourceTranslation,
                bilingualLyrics = LrcMerger.merge(sourceLyrics.original, sourceTranslation),
            )
        } else {
            metadataAssets
        }

        return DownloadMetadataResult(
            assets = resolvedAssets,
            metadataError = metadataError,
        )
    }

    private fun emptyTrackAssets() = TrackAssets(
        coverBytes = null,
        coverMimeType = null,
        originalLyrics = "",
        translatedLyrics = "",
        bilingualLyrics = "",
    )
}
