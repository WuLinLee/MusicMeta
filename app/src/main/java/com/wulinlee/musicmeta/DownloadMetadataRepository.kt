package com.wulinlee.musicmeta

import kotlinx.coroutines.CancellationException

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

internal data class DownloadMetadataAssetsResult(
    val assets: TrackAssets,
    val metadataError: Exception?,
)

/**
 * Coordinates general metadata assets and lyrics from the selected audio source.
 *
 * The two steps are intentionally separate so the UI can report a general metadata error at
 * the same point as before, before waiting for the selected source's lyric request to finish.
 */
internal class DownloadMetadataRepository(
    private val trackAssetsDataSource: TrackAssetsDataSource,
    private val sourceLyricsDataSource: SourceLyricsDataSource,
) {
    suspend fun fetchGeneralAssets(track: MusicTrack): DownloadMetadataAssetsResult {
        return try {
            DownloadMetadataAssetsResult(
                assets = trackAssetsDataSource.fetchAssets(track),
                metadataError = null,
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // Metadata failures are reported by the UI, but do not prevent a best-effort source
            // lyric request or the rest of the download pipeline.
            DownloadMetadataAssetsResult(
                assets = emptyTrackAssets(),
                metadataError = error,
            )
        }
    }

    suspend fun mergeSelectedSourceLyrics(
        metadataAssets: TrackAssets,
        sourceSong: FlacSiteSong?,
        cookie: String?,
        userAgent: String,
    ): TrackAssets {
        val sourceLyrics = sourceSong?.let { candidate ->
            try {
                sourceLyricsDataSource.fetchLyrics(
                    song = candidate,
                    cookie = cookie,
                    userAgent = userAgent,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                PreviewLyrics()
            }
        } ?: PreviewLyrics()

        val sourceTranslation = sourceLyrics.translated.ifBlank { metadataAssets.translatedLyrics }
        return if (sourceLyrics.original.isNotBlank()) {
            metadataAssets.copy(
                originalLyrics = sourceLyrics.original,
                translatedLyrics = sourceTranslation,
                bilingualLyrics = LrcMerger.merge(sourceLyrics.original, sourceTranslation),
            )
        } else {
            metadataAssets
        }
    }

    private fun emptyTrackAssets() = TrackAssets(
        coverBytes = null,
        coverMimeType = null,
        originalLyrics = "",
        translatedLyrics = "",
        bilingualLyrics = "",
    )
}
