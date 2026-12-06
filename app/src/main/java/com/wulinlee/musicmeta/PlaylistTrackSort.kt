package com.wulinlee.musicmeta

import java.util.Locale

internal enum class PlaylistTrackSortMode(
    val description: String,
    val buttonLabel: String,
) {
    NEWEST_FIRST("加入时间：新到旧", "新→旧"),
    OLDEST_FIRST("加入时间：旧到新", "旧→新"),
    TITLE_A_TO_Z("歌曲名称：A–Z", "A–Z");

    fun next(): PlaylistTrackSortMode = when (this) {
        NEWEST_FIRST -> OLDEST_FIRST
        OLDEST_FIRST -> TITLE_A_TO_Z
        TITLE_A_TO_Z -> NEWEST_FIRST
    }

    companion object {
        fun fromPreference(value: String?): PlaylistTrackSortMode =
            values().firstOrNull { it.name == value } ?: NEWEST_FIRST
    }
}

/**
 * Sorts the displayed playlist rows without changing the playlist's authoritative playback order.
 * NetEase "trackIds.at" is the time a song was added to the playlist (milliseconds).
 * Older cached rows that do not have this timestamp remain stable at the bottom of date sorts.
 */
internal fun sortPlaylistTracks(
    tracks: List<MusicTrack>,
    mode: PlaylistTrackSortMode,
): List<MusicTrack> {
    val indexed = tracks.withIndex()
    return when (mode) {
        PlaylistTrackSortMode.TITLE_A_TO_Z -> indexed.sortedWith(
            compareBy<IndexedValue<MusicTrack>> { it.value.title.lowercase(Locale.ROOT) }
                .thenBy { it.index },
        ).map { it.value }
        PlaylistTrackSortMode.NEWEST_FIRST,
        PlaylistTrackSortMode.OLDEST_FIRST,
        -> indexed.sortedWith(Comparator { left, right ->
            val leftTime = left.value.playlistAddedAtMs
            val rightTime = right.value.playlistAddedAtMs
            val leftKnown = leftTime > 0L
            val rightKnown = rightTime > 0L
            when {
                leftKnown && !rightKnown -> -1
                !leftKnown && rightKnown -> 1
                leftKnown && rightKnown && leftTime != rightTime ->
                    if (mode == PlaylistTrackSortMode.NEWEST_FIRST) {
                        rightTime.compareTo(leftTime)
                    } else {
                        leftTime.compareTo(rightTime)
                    }
                else -> left.index.compareTo(right.index)
            }
        }).map { it.value }
    }
}
