package com.wulinlee.musicmeta.ui.screens.playlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wulinlee.musicmeta.MusicTrack
import com.wulinlee.musicmeta.PublicPlaylist
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Accent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Ink
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SoftAccent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SurfaceColor

/**
 * Playlist LazyList content extracted from MusicMetaApp.
 *
 * The parent remains the owner of playlist state, filtering, paging, selection,
 * playback state and all business callbacks. This function only composes existing
 * list UI and forwards actions; it is not a navigation destination.
 */
internal fun LazyListScope.playlistTrackListContent(
    playlist: PublicPlaylist,
    filterText: String,
    isFilteringTracks: Boolean,
    filteredCount: Int,
    currentPage: Int,
    visibleTracks: List<MusicTrack>,
    loadedTrackCount: Int = visibleTracks.size,
    isLoadingPage: Boolean,
    loadMoreFailed: Boolean = false,
    onRetryLoadMore: () -> Unit = {},
    busy: Boolean,
    isPreviewPlaying: Boolean,
    previewCurrentPlaylistId: Long?,
    previewCurrentTrack: MusicTrack?,
    highlightedPlaylistMode: String,
    highlightedPlaylistTrackId: Long?,
    inputMode: String,
    selectedTrackId: Long?,
    onFilterTextChange: (String) -> Unit,
    onFindSource: (MusicTrack) -> Unit,
    onFindAndPlay: (MusicTrack) -> Unit,
    onQueueNext: (MusicTrack) -> Unit,
    onCopyTrack: (MusicTrack) -> Unit,
    inlineSearchResultsContent: @Composable (MusicTrack) -> Unit,
    selectionMode: Boolean = false,
    selectedTrackIds: Set<Long> = emptySet(),
    onEnterSelection: (MusicTrack) -> Unit = {},
    onToggleSelection: (MusicTrack) -> Unit = {},
) {
    playlistHeaderContent(
        coverUrl = playlist.coverUrl,
        name = playlist.name,
        creator = playlist.creator,
        loadedTrackCount = loadedTrackCount,
        totalTrackCount = playlist.totalTrackCount,
    )

    item(key = "track-filter", contentType = "filter") {
        OutlinedTextField(
            value = filterText,
            onValueChange = onFilterTextChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("筛选歌曲") },
            placeholder = { Text("按歌名或歌手查找") },
            shape = RoundedCornerShape(15.dp),
            enabled = !busy,
        )
    }

    item(key = "track-heading", contentType = "list-heading") {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("歌曲列表", fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                Text(
                    if (isFilteringTracks) "正在搜索整份歌单 · 当前匹配 ${filteredCount} 首"
                    else "核对版本后下载，自动写入标签",
                    fontSize = 12.sp,
                    color = SubInk,
                )
            }
            Surface(color = SoftAccent, shape = CircleShape) {
                Text(
                    playlist.totalTrackCount.toString(),
                    color = Accent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }

    if (isLoadingPage && visibleTracks.isEmpty()) {
        item(key = "page-loading", contentType = "loading-state") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = SurfaceColor,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Accent, strokeWidth = 2.dp)
                    Spacer(Modifier.size(9.dp))
                    Text("正在加载第 $currentPage 页…", color = SubInk, fontSize = 12.sp)
                }
            }
        }
    } else if (visibleTracks.isEmpty()) {
        item(key = "page-empty", contentType = "empty-state") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = SurfaceColor,
            ) {
                Text(
                    when {
                        isFilteringTracks -> "正在搜索整份歌单，请稍候……"
                        filterText.isBlank() -> "这一页暂时没有歌曲，点一下页码可重试。"
                        else -> "没有找到匹配歌曲。"
                    },
                    color = SubInk,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
    } else {
        items(visibleTracks, key = { "track-" + it.id }, contentType = { "track" }) { track ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val isActuallyPlaying = isPreviewPlaying &&
                    previewCurrentPlaylistId == playlist.id &&
                    previewCurrentTrack?.id == track.id
                val isLocated = highlightedPlaylistMode == inputMode && highlightedPlaylistTrackId == track.id
                val rowHighlightLabel = when {
                    isActuallyPlaying -> "正在播放"
                    isLocated -> "已定位"
                    else -> null
                }
                playlistTrackRow(
                    track = track,
                    busy = busy,
                    onFindSource = { onFindSource(track) },
                    onFindAndPlay = { onFindAndPlay(track) },
                    onQueueNext = { onQueueNext(track) },
                    onCopy = { onCopyTrack(track) },
                    highlightLabel = rowHighlightLabel,
                    selectionMode = selectionMode,
                    isSelected = track.id in selectedTrackIds,
                    onEnterSelection = { onEnterSelection(track) },
                    onToggleSelection = { onToggleSelection(track) },
                )
                if (selectedTrackId == track.id) {
                    inlineSearchResultsContent(track)
                }
            }
        }
    }

    if (isLoadingPage && visibleTracks.isNotEmpty()) {
        item(key = "playlist-load-more-loading", contentType = "loading-state") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Accent, strokeWidth = 2.dp)
                Spacer(Modifier.size(8.dp))
                Text("正在加载更多歌曲…", color = SubInk, fontSize = 11.sp)
            }
        }
    }

    if (loadMoreFailed) {
        item(key = "playlist-load-more-retry", contentType = "retry-state") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text("加载更多歌曲失败", color = SubInk, fontSize = 11.sp)
                TextButton(onClick = onRetryLoadMore) {
                    Text("重试", color = Accent, fontSize = 11.sp)
                }
            }
        }
    }
}
