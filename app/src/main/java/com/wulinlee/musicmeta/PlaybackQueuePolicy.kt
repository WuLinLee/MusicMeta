package com.wulinlee.musicmeta

/** Avoid recently played items in shuffle mode, with a safe fallback for very short queues. */
internal fun <T> shuffleCandidates(
    items: List<T>,
    currentKey: String,
    recentKeys: Set<String>,
    keyOf: (T) -> String,
): List<T> {
    val alternatives = items.filter { keyOf(it) != currentKey }
    if (alternatives.isEmpty()) return emptyList()
    val fresh = alternatives.filterNot { keyOf(it) in recentKeys }
    return fresh.ifEmpty { alternatives }
}

/**
 * For paged playlists, recent positions are remembered too, so unloaded pages can avoid replaying
 * just-played songs even before their track IDs have been loaded into memory.
 */
internal fun shuffleCandidatePositions(
    totalCount: Int,
    currentIndex: Int,
    recentPositions: Set<Int>,
    recentTrackKeys: Set<String>,
    trackKeyAt: (Int) -> String?,
): List<Int> {
    val alternatives = (0 until totalCount.coerceAtLeast(0)).filter { it != currentIndex }
    if (alternatives.isEmpty()) return emptyList()
    val fresh = alternatives.filter { position ->
        position !in recentPositions && trackKeyAt(position)?.let { it !in recentTrackKeys } != false
    }
    return fresh.ifEmpty { alternatives }
}

internal fun findPlaylistTrackPosition(
    trackId: Long,
    playlist: PublicPlaylist,
    pageCache: Map<String, List<MusicTrack>>,
    mode: String,
): Int? {
    val fromBase = playlist.tracks.indexOfFirst { it.id == trackId }
    if (fromBase >= 0) return fromBase
    val prefix = "$mode:${playlist.id}:"
    return pageCache.entries.asSequence()
        .filter { it.key.startsWith(prefix) }
        .mapNotNull { entry ->
            val parts = entry.key.split(":")
            val pageSize = parts.getOrNull(2)?.toIntOrNull() ?: return@mapNotNull null
            val page = parts.getOrNull(3)?.toIntOrNull() ?: return@mapNotNull null
            val localIndex = entry.value.indexOfFirst { it.id == trackId }
            if (localIndex < 0) null else (page - 1) * pageSize + localIndex
        }
        .minOrNull()
}

internal fun playlistTrackAtPosition(
    position: Int,
    playlist: PublicPlaylist,
    pageCache: Map<String, List<MusicTrack>>,
    mode: String,
): MusicTrack? {
    if (position < 0) return null
    playlist.tracks.getOrNull(position)?.let { return it }
    val prefix = "$mode:${playlist.id}:"
    return pageCache.entries.asSequence()
        .filter { it.key.startsWith(prefix) }
        .mapNotNull { entry ->
            val parts = entry.key.split(":")
            val pageSize = parts.getOrNull(2)?.toIntOrNull() ?: return@mapNotNull null
            val page = parts.getOrNull(3)?.toIntOrNull() ?: return@mapNotNull null
            val localIndex = position - (page - 1) * pageSize
            entry.value.getOrNull(localIndex)
        }
        .firstOrNull()
}


/** Keep a bounded LRU-style history in memory; callers own the state and never persist it. */
internal fun rememberRecentTrackKeys(
    previousKeys: List<String>,
    sourceKey: String,
    playlistMode: String?,
    playlistId: Long?,
    trackId: Long?,
    maxEntries: Int = 12,
): List<String> {
    val additions = buildList {
        if (sourceKey.isNotBlank()) add(sourceKey)
        if (playlistMode != null && playlistId != null && trackId != null && playlistId > 0L && trackId > 0L) {
            add(MusicMetaPersistence.playlistTrackKey(playlistMode, playlistId, trackId))
        }
    }
    return (previousKeys.filterNot { it in additions } + additions)
        .filter(String::isNotBlank)
        .distinct()
        .takeLast(maxEntries.coerceAtLeast(1))
}

/** Resolve preview navigation from the playing track's playlist, independent of the visible tab. */
internal fun previewPlaylistModeForTrack(
    currentPlaylistId: Long?,
    likedPlaylistId: Long?,
    publicPlaylistId: Long?,
    fallbackMode: String,
): String = when {
    currentPlaylistId != null && currentPlaylistId == likedPlaylistId -> "liked"
    currentPlaylistId != null && currentPlaylistId == publicPlaylistId -> "playlist"
    else -> fallbackMode
}

/**
 * Keep the playlist that owns a preview track stable when a matching audio source is selected.
 * History wins, then a context already attached to the same track, then the visible playlist
 * for a newly selected row. A search-result list is never treated as playlist identity.
 */
internal fun resolvePreviewPlaylistId(
    requestedTrackId: Long?,
    historyTrackId: Long?,
    historyPlaylistId: Long?,
    currentTrackId: Long?,
    currentPlaylistId: Long?,
    selectedTrackId: Long?,
    visiblePlaylistId: Long?,
): Long? {
    if (requestedTrackId == null) return null
    return when {
        historyTrackId == requestedTrackId && historyPlaylistId != null -> historyPlaylistId
        currentTrackId == requestedTrackId && currentPlaylistId != null -> currentPlaylistId
        selectedTrackId == requestedTrackId -> visiblePlaylistId
        else -> null
    }
}


/** Pushes an actually played queue position onto a bounded navigation history stack. */
internal fun rememberPlayedQueuePosition(
    history: List<Int>,
    position: Int,
    maxEntries: Int = 64,
): List<Int> {
    if (position < 0 || maxEntries <= 0) return history
    return (history + position).takeLast(maxEntries)
}

/** Pops, rather than merely peeks, the most recently played position for shuffle-previous. */
internal fun popPlayedQueuePosition(history: List<Int>): Pair<Int?, List<Int>> =
    if (history.isEmpty()) null to history else history.last() to history.dropLast(1)

/**
 * Finds a snapshot track in whichever playlist snapshot/page cache currently owns it. Playback can
 * outlive a tab switch, so the visible tab's list must not be the only lookup source.
 */
internal fun resolveLoadedPlaylistTrack(
    trackId: Long?,
    playlistMode: String?,
    playlistId: Long?,
    publicPlaylist: PublicPlaylist?,
    likedPlaylist: PublicPlaylist?,
    pageCache: Map<String, List<MusicTrack>>,
): MusicTrack? {
    if (trackId == null) return null
    val requestedMode = playlistMode?.takeIf { it == "playlist" || it == "liked" }
    val candidates = listOfNotNull(
        publicPlaylist?.takeIf { playlistId == null || it.id == playlistId }
            ?.takeIf { requestedMode == null || requestedMode == "playlist" }
            ?.let { "playlist" to it },
        likedPlaylist?.takeIf { playlistId == null || it.id == playlistId }
            ?.takeIf { requestedMode == null || requestedMode == "liked" }
            ?.let { "liked" to it },
    )
    for ((mode, playlist) in candidates) {
        playlist.tracks.firstOrNull { it.id == trackId }?.let { return it }
        val prefix = "$mode:${playlist.id}:"
        pageCache.entries.asSequence()
            .filter { it.key.startsWith(prefix) }
            .flatMap { it.value.asSequence() }
            .firstOrNull { it.id == trackId }
            ?.let { return it }
    }
    return null
}

internal fun playlistVisibleTrackIndex(
    visibleTracks: List<MusicTrack>,
    trackId: Long?,
): Int = if (trackId == null) -1 else visibleTracks.indexOfFirst { it.id == trackId }
