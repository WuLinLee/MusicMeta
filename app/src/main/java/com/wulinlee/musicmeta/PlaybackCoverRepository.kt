package com.wulinlee.musicmeta

/** Resolves a cover URL using the exact selected audio source. */
interface SelectedSourceCoverDataSource {
    suspend fun resolveCoverUrl(song: FlacSiteSong): String
}

/** Independent metadata-service fallback for a selected source result. */
interface MetadataCoverDataSource {
    suspend fun resolveSourceCoverUrl(song: FlacSiteSong): String
}

/**
 * Resolves the selected source's cover first, then falls back to the independent metadata
 * provider when the selected source returns no usable URL or fails.
 */
internal class PlaybackCoverRepository(
    private val selectedSourceCoverDataSource: SelectedSourceCoverDataSource,
    private val metadataCoverDataSource: MetadataCoverDataSource,
) {
    suspend fun resolveCoverUrl(song: FlacSiteSong): String {
        val sourceCover = runCatching {
            selectedSourceCoverDataSource.resolveCoverUrl(song)
        }.getOrDefault("")
        if (sourceCover.isNotBlank()) return sourceCover

        return runCatching {
            metadataCoverDataSource.resolveSourceCoverUrl(song)
        }.getOrDefault("")
    }
}
