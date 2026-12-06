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
        if (batchOffset < expectedOffset) continue
        if (batchOffset > expectedOffset) break

        val remaining = (playlist.totalTrackCount - tracks.size).coerceAtLeast(0)
        tracks += batchTracks.take(remaining)
        expectedOffset = tracks.size
        if (expectedOffset >= playlist.totalTrackCount) break
    }
    return tracks.distinctBy { it.id }.take(playlist.totalTrackCount)
}
