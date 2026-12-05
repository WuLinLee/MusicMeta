package com.wulinlee.musicmeta.ui.screens.local

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wulinlee.musicmeta.FlacSiteSong
import com.wulinlee.musicmeta.LocalAudioTrack
import com.wulinlee.musicmeta.R
import com.wulinlee.musicmeta.ui.components.MusicTrackRow
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Accent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk

/**
 * Local-library rows always play on tap. Their appearance is delegated to the same
 * row component used by playlist tracks so cover size, text and spacing stay in sync.
 */
internal fun LazyListScope.localMusicContent(
    visibleTracks: List<LocalAudioTrack>,
    currentPage: Int,
    pageSize: Int,
    filterText: String,
    isRestoringCaches: Boolean,
    isScanningLocalMusic: Boolean,
    sortDescription: String,
    previewSong: FlacSiteSong?,
    isPreviewPlaying: Boolean,
    highlightedTrackUri: String,
    onFilterChange: (String) -> Unit,
    onScan: () -> Unit,
    onSortClick: () -> Unit,
    onPlayTrack: (LocalAudioTrack, List<LocalAudioTrack>) -> Unit,
    onQueueNext: (LocalAudioTrack, List<LocalAudioTrack>) -> Unit,
    onCopyTrack: (String, String) -> Unit,
) {
    item(key = "local-controls") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = filterText,
                onValueChange = onFilterChange,
                modifier = Modifier.weight(1f).height(50.dp),
                singleLine = true,
                label = { Text("搜索本地歌曲", fontSize = 10.sp) },
                shape = RoundedCornerShape(12.dp),
            )
            OutlinedButton(
                onClick = onScan,
                enabled = !isRestoringCaches && !isScanningLocalMusic,
                modifier = Modifier.height(42.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 9.dp, vertical = 0.dp),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(if (isRestoringCaches) "恢复中" else if (isScanningLocalMusic) "扫描中" else "扫描", fontSize = 11.sp)
            }
            IconButton(
                onClick = onSortClick,
                enabled = !isRestoringCaches && !isScanningLocalMusic,
                modifier = Modifier.size(30.dp).semantics { contentDescription = "本地音乐排序：$sortDescription，点击切换" },
            ) {
                Icon(
                    painter = painterResource(R.drawable.lucide_arrow_up_down),
                    contentDescription = null,
                    tint = if (isRestoringCaches || isScanningLocalMusic) SubInk else Accent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }

    val pageTracks = visibleTracks.drop((currentPage - 1) * pageSize).take(pageSize)
    if (visibleTracks.isEmpty()) {
        item(key = "local-empty") {
            Text(
                when {
                    isRestoringCaches -> "正在恢复上次的本地曲库…"
                    isScanningLocalMusic -> "正在扫描本地音乐…"
                    else -> "没有找到歌曲。首次使用请点击扫描，或在设置中选择本地音乐文件夹。"
                },
                color = SubInk,
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                fontSize = 12.sp,
            )
        }
    }

    items(pageTracks, key = { "local-" + it.uri }) { track ->
        val uri = track.uri.toString()
        val isActuallyPlaying = previewSong?.platform == "local" &&
            previewSong?.id == uri && isPreviewPlaying
        val isLocalHighlight = highlightedTrackUri == uri ||
            (previewSong?.platform == "local" && previewSong?.id == uri)
        val playTrack = { onPlayTrack(track, visibleTracks) }
        MusicTrackRow(
            title = track.title,
            artists = track.artist,
            album = track.album,
            coverUrl = track.coverUri,
            busy = isRestoringCaches || isScanningLocalMusic,
            onQueueNext = { onQueueNext(track, visibleTracks) },
            onCopy = { onCopyTrack(track.title, track.artist) },
            onPlay = playTrack,
            onRowClick = playTrack,
            highlightLabel = if (isLocalHighlight) {
                if (isActuallyPlaying) "正在播放" else "已定位"
            } else null,
            playActionDescription = if (isActuallyPlaying) "暂停本地歌曲" else "播放本地歌曲",
            isPlaying = isActuallyPlaying,
        )
    }
}
