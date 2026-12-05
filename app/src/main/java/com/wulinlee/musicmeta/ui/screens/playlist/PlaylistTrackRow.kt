package com.wulinlee.musicmeta.ui.screens.playlist

import androidx.compose.runtime.Composable
import com.wulinlee.musicmeta.MusicTrack
import com.wulinlee.musicmeta.ui.components.MusicTrackRow

/**
 * Playlist track row presentation extracted from MusicMetaApp.
 *
 * The parent still owns the selected track, busy state and all actions;
 * this wrapper delegates the shared visuals to the row used by local music too.
 */
@Composable
internal fun playlistTrackRow(
    track: MusicTrack,
    busy: Boolean,
    onFindSource: () -> Unit,
    onFindAndPlay: () -> Unit,
    onQueueNext: () -> Unit,
    onCopy: () -> Unit,
    highlightLabel: String? = null,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onEnterSelection: () -> Unit = {},
    onToggleSelection: () -> Unit = {},
) {
    MusicTrackRow(
        title = track.title,
        artists = track.artists,
        album = track.album,
        coverUrl = track.coverUrl,
        busy = busy,
        onQueueNext = onQueueNext,
        onCopy = onCopy,
        onFindSource = onFindSource,
        onPlay = onFindAndPlay,
        highlightLabel = highlightLabel,
        selectionMode = selectionMode,
        isSelected = isSelected,
        onToggleSelection = onToggleSelection,
        playActionDescription = "查找并播放第一个匹配音源",
    )
}
