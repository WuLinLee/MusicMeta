package com.wulinlee.musicmeta

/**
 * Returns the contiguous prefix of a playlist that is already available locally.
 *
 * Old releases could cache a later page before earlier pages. A continuous list must not
 * compress such gaps, or the displayed order and scroll-to-track positions become incorrect.
 */
internal fun continuousPlaylistTracks(
    mode: String,
    playlist: PublicPlaylist?,
    pageCache: Map<String, List<MusicTrack>>,
): List<MusicTrack> {
    playlist ?: return emptyList()
    val tracks = playlist.tracks.take(playlist.totalTrackCount).toMutableList()
    if (tracks.size >= playlist.totalTrackCount) return tracks.distinctBy { it.id }

    val prefix = "${mode}:${playlist.id}:100:"
    val cachedBatches = pageCache.entries.mapNotNull { (key, batchTracks) ->
        if (!key.startsWith(prefix)) return@mapNotNull null
        val batchNumber = key.substringAfterLast(':').toIntOrNull() ?: return@mapNotNull null
        batchNumber to batchTracks
    }.sortedBy { it.first }

    var expectedOffset = tracks.size
    for ((batchNumber, batchTracks) in cachedBatches) {
        val batchOffset = (batchNumber - 1) * 100
        if (batchOffset > expectedOffset) break

        // The initial playlist response may be shorter than 100 tracks. In that case,
        // append the uncached tail of batch 1 rather than skipping the whole batch.
        val alreadyCoveredInBatch = (expectedOffset - batchOffset)
            .coerceIn(0, batchTracks.size)
        val remaining = (playlist.totalTrackCount - tracks.size).coerceAtLeast(0)
        val newTracks = batchTracks.drop(alreadyCoveredInBatch).take(remaining)
        if (newTracks.isNotEmpty()) {
            tracks += newTracks
            expectedOffset = tracks.size
        }
        if (expectedOffset >= playlist.totalTrackCount) break
    }
    return tracks.distinctBy { it.id }.take(playlist.totalTrackCount)
}
