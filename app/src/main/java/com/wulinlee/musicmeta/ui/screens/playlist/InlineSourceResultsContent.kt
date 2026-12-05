package com.wulinlee.musicmeta.ui.screens.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wulinlee.musicmeta.CopyGlyph
import com.wulinlee.musicmeta.FlacSiteSong
import com.wulinlee.musicmeta.MusicSourceConfig
import com.wulinlee.musicmeta.MusicTrack
import com.wulinlee.musicmeta.PlayGlyph
import com.wulinlee.musicmeta.R
import com.wulinlee.musicmeta.SourceCoverImage
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Accent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.PageBackground
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SoftAccent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SurfaceColor

/**
 * Inline source-result panel extracted from MusicMetaApp.
 *
 * The parent keeps source/platform selection, search, preview, copy and download
 * operations. This component only presents their current values and forwards events.
 */
@Composable
internal fun InlineSourceResultsContent(
    isSearchingFlac: Boolean,
    selectedTrack: MusicTrack?,
    flacResults: List<FlacSiteSong>,
    sourceProvider: String,
    flacPlatform: String,
    selectedQuality: String,
    isPreviewLoading: Boolean,
    isPreviewPlaying: Boolean,
    previewingSourceKey: String?,
    isResolvingUrl: Boolean,
    isDownloading: Boolean,
    activeDownloadSourceKey: String?,
    onPlatformChange: (String) -> Unit,
    onQualityChange: (String) -> Unit,
    onPlay: (FlacSiteSong) -> Unit,
    onCopy: (FlacSiteSong) -> Unit,
    onDownload: (FlacSiteSong) -> Unit,
    coverResolver: suspend (FlacSiteSong) -> String,
    selectionMode: Boolean = false,
    selectedSourceKeys: Set<String> = emptySet(),
    onEnterSelection: (FlacSiteSong) -> Unit = {},
    onToggleSelection: (FlacSiteSong) -> Unit = {},
) {
    when {
        isSearchingFlac -> {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceColor),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Accent,
                        strokeWidth = 2.dp,
                    )
                    Column {
                        Text("正在找音源", fontWeight = FontWeight.SemiBold)
                        Text(
                            selectedTrack?.let { it.title + " · " + it.artists }.orEmpty(),
                            color = SubInk,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        flacResults.isNotEmpty() -> {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceColor),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("选择音源", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(selectedTrack?.title.orEmpty(), color = SubInk, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Row(
                            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            MusicSourceConfig.platformsFor(sourceProvider).forEach { option ->
                                FilterChip(
                                    selected = flacPlatform == option.id,
                                    onClick = {
                                        if (flacPlatform != option.id) {
                                            onPlatformChange(option.id)
                                        }
                                    },
                                    label = { Text(option.label, fontSize = 10.sp) },
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("下载音质", fontWeight = FontWeight.Medium, fontSize = 11.sp, color = SubInk)
                        Text(if (selectedQuality == "FLAC") "输出 FLAC" else "输出 MP3 · $selectedQuality", color = SubInk, fontSize = 10.sp)
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        CompactQualityOption("128k", selectedQuality == "128k", !isDownloading && !isResolvingUrl) { onQualityChange("128k") }
                        CompactQualityOption("320k", selectedQuality == "320k", !isDownloading && !isResolvingUrl) { onQualityChange("320k") }
                        CompactQualityOption("FLAC", selectedQuality == "FLAC", !isDownloading && !isResolvingUrl) { onQualityChange("FLAC") }
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .heightIn(max = 280.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        flacResults.forEach { song ->
                            val isActiveDownload = activeDownloadSourceKey == sourceSelectionKey(song) && (isResolvingUrl || isDownloading)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(PageBackground)
                                    .padding(horizontal = 9.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (selectionMode) {
                                    Checkbox(
                                        checked = sourceSelectionKey(song) in selectedSourceKeys,
                                        onCheckedChange = { onToggleSelection(song) },
                                    )
                                }
                                SourceCoverImage(
                                    song = song,
                                    size = 40.dp,
                                    coverResolver = coverResolver,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        song.title,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        listOf(song.artist, song.album).filter { it.isNotBlank() }.joinToString(" · "),
                                        color = SubInk,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (song.platform.startsWith("gd:")) {
                                        Text(
                                            "GD Studio · " + MusicSourceConfig.labelForPlatform(song.platform.removePrefix("gd:")),
                                            color = Accent,
                                            fontSize = 10.sp,
                                        )
                                    } else if (
                                        sourceProvider == MusicSourceConfig.BACKEND_GD_STUDIO &&
                                        song.platform in setOf("wyy", "netease")
                                    ) {
                                        Text("备用源 · flac.music.hi.cn", color = Accent, fontSize = 10.sp)
                                    }
                                }
                                if (!selectionMode) {
                                    IconButton(
                                        onClick = { onPlay(song) },
                                        enabled = !isPreviewLoading && !isResolvingUrl && !isDownloading,
                                        modifier = Modifier.size(28.dp).semantics {
                                            contentDescription = "播放音源"
                                        },
                                    ) {
                                        PlayGlyph(
                                            isPlaying = previewingSourceKey == song.platform + ":" + song.id && isPreviewPlaying,
                                            isLoading = previewingSourceKey == song.platform + ":" + song.id && isPreviewLoading,
                                        )
                                    }
                                    IconButton(
                                        onClick = { onCopy(song) },
                                        modifier = Modifier.size(28.dp).semantics {
                                            contentDescription = "复制歌曲名和艺人"
                                        },
                                    ) {
                                        Icon(painterResource(R.drawable.lucide_copy), contentDescription = null, tint = SubInk, modifier = Modifier.size(16.dp))
                                    }
                                    Box(
                                        modifier = Modifier.size(28.dp)
                                            .pointerInput(song.id, song.platform, selectionMode, isResolvingUrl, isDownloading) {
                                                detectTapGestures(
                                                    onTap = { if (!isResolvingUrl && !isDownloading) onDownload(song) },
                                                    onLongPress = { if (!selectionMode) onEnterSelection(song) },
                                                )
                                            }
                                            .semantics { contentDescription = "下载音源；长按加入多选" },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (isActiveDownload) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                strokeWidth = 2.dp,
                                                color = Accent,
                                            )
                                        } else {
                                            Icon(painterResource(R.drawable.lucide_download), contentDescription = null, tint = Accent, modifier = Modifier.size(17.dp))
                                        }
                                    }
                                }               }
                            }
                        }
                    }
                }
            }
        }
    }

@Composable
private fun CompactQualityOption(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) SoftAccent else PageBackground,
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            color = if (selected) Accent else SubInk,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

internal fun sourceSelectionKey(song: FlacSiteSong): String = song.platform + ":" + song.id

/**
 * Empty-playlist message retained under the original LazyList key.
 * The caller continues to decide whether this item is shown.
 */
internal fun LazyListScope.playlistEmptyStateContent() {
    item(key = "empty-playlist") {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceColor),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Surface(modifier = Modifier.size(68.dp), color = SoftAccent, shape = CircleShape) {
                    Box(contentAlignment = Alignment.Center) {
                        Surface(modifier = Modifier.size(26.dp), shape = CircleShape, color = Accent) {}
                    }
                }
                Text("从公开歌单开始", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Text(
                    "粘贴网易云分享链接或歌单 ID。同步成功后，歌曲和音源都在这个页面完成。",
                    color = SubInk,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            }
        }
    }
}
