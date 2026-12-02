package com.wulinlee.musicmeta.ui.screens.local

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Modifier
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.wulinlee.musicmeta.FlacSiteSong
import com.wulinlee.musicmeta.LocalAudioTrack
import com.wulinlee.musicmeta.R
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Accent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Ink
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SoftAccent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SurfaceColor

/**
 * Local-library list content extracted from the original MusicMetaApp.
 *
 * The parent remains the state owner: filtering, scanning, sorting, playback,
 * queue changes and list state are supplied through values and callbacks.
 * Keeping this as a LazyListScope extension preserves the existing LazyColumn
 * item keys, pagination and scroll behavior while preparing a later route split.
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
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = filterText,
                onValueChange = onFilterChange,
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("搜索本地歌曲") },
            )
            OutlinedButton(
                onClick = onScan,
                enabled = !isRestoringCaches && !isScanningLocalMusic,
            ) {
                Text(
                    if (isRestoringCaches) "恢复中"
                    else if (isScanningLocalMusic) "扫描中"
                    else "扫描"
                )
            }
            IconButton(
                onClick = onSortClick,
                enabled = !isRestoringCaches && !isScanningLocalMusic,
                modifier = Modifier.semantics {
                    contentDescription = "本地音乐排序：${sortDescription}，点击切换"
                },
            ) {
                Icon(
                    painter = painterResource(R.drawable.lucide_arrow_up_down),
                    contentDescription = null,
                    tint = if (isRestoringCaches || isScanningLocalMusic) SubInk else Accent,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }

    val pageTracks = visibleTracks
        .drop((currentPage - 1) * pageSize)
        .take(pageSize)

    if (visibleTracks.isEmpty()) {
        item(key = "local-empty") {
            Text(
                when {
                    isRestoringCaches -> "正在恢复上次的本地曲库…"
                    isScanningLocalMusic -> "正在扫描本地音乐…"
                    else -> "没有找到歌曲。首次使用请点击扫描，或在设置中选择本地音乐文件夹。"
                },
                color = SubInk,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
        }
    }

    items(pageTracks, key = { "local-" + it.uri }) { track ->
        val isActuallyPlaying = previewSong?.platform == "local" &&
            previewSong.id == track.uri.toString() && isPreviewPlaying
        val isLocalHighlight = highlightedTrackUri == track.uri.toString() ||
            (previewSong?.platform == "local" && previewSong.id == track.uri.toString())
        val rowShape = RoundedCornerShape(18.dp)

        Card(
            Modifier
                .fillMaxWidth()
                .then(if (isLocalHighlight) Modifier.border(1.5.dp, Accent, rowShape) else Modifier)
                .pointerInput(track.uri) {
                    detectTapGestures(
                        onTap = { onPlayTrack(track, visibleTracks) },
                        onLongPress = { onCopyTrack(track.title, track.artist) },
                    )
                },
            shape = rowShape,
            colors = CardDefaults.cardColors(
                containerColor = if (isLocalHighlight) SoftAccent else SurfaceColor
            ),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AsyncImage(
                    model = track.coverUri.takeIf { it.isNotBlank() },
                    contentDescription = "本地歌曲封面；点击加入下一首",
                    placeholder = painterResource(R.drawable.musicmeta_cover),
                    error = painterResource(R.drawable.musicmeta_cover),
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onQueueNext(track, visibleTracks) },
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        track.title,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(track.artist, color = SubInk, fontSize = 12.dp.value.let { androidx.compose.ui.unit.sp(it) }, maxLines = 1)
                    if (track.album.isNotBlank()) {
                        Text(track.album, color = SubInk, fontSize = 10.dp.value.let { androidx.compose.ui.unit.sp(it) }, maxLines = 1)
                    }
                    if (isLocalHighlight) {
                        Text(
                            if (isActuallyPlaying) "正在播放" else "已定位",
                            color = Accent,
                            fontSize = 10.dp.value.let { androidx.compose.ui.unit.sp(it) },
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        )
                    }
                }
                Text(if (isActuallyPlaying) "♫" else "▶", color = Accent)
            }
        }
    }
}
