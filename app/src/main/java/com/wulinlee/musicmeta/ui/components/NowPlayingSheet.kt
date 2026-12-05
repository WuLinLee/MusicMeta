package com.wulinlee.musicmeta

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import coil.compose.AsyncImage
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Accent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Ink
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SoftAccent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SurfaceColor

@Composable
internal fun MiniPlayer(
    song: FlacSiteSong,
    coverUrl: String,
    isPlaying: Boolean,
    isLoading: Boolean,
    positionMsProvider: () -> Int,
    durationMs: Int,
    onOpenNowPlaying: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    playbackMode: Int,
    onCyclePlaybackMode: () -> Unit,
) {
    val positionMs = positionMsProvider()
    Card(
        onClick = onOpenNowPlaying,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, top = 8.dp, end = 5.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                AsyncImage(
                    model = coverUrl.takeIf { it.isNotBlank() },
                    contentDescription = "正在播放封面",
                    placeholder = painterResource(R.drawable.musicmeta_cover),
                    error = painterResource(R.drawable.musicmeta_cover),
                    modifier = Modifier.size(43.dp).clip(RoundedCornerShape(9.dp)),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        song.title,
                        color = Ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(song.artist, color = SubInk, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        formatNowPlayingTime(positionMs) + " / " + formatNowPlayingTime(durationMs),
                        color = SubInk,
                        fontSize = 10.sp,
                    )
                }
                Box(
                    modifier = Modifier.size(32.dp).clickable(enabled = !isLoading, onClick = onPrevious)
                        .semantics { contentDescription = "上一首" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.lucide_skip_back), contentDescription = null, tint = Accent, modifier = Modifier.size(17.dp))
                }
                Box(
                    modifier = Modifier.size(32.dp).clickable(enabled = !isLoading, onClick = onTogglePlayPause)
                        .semantics { contentDescription = if (isPlaying) "暂停播放" else "继续播放" },
                    contentAlignment = Alignment.Center,
                ) { PlayGlyph(isPlaying = isPlaying, isLoading = isLoading) }
                Box(
                    modifier = Modifier.size(32.dp).clickable(enabled = !isLoading, onClick = onNext)
                        .semantics { contentDescription = "下一首" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.lucide_skip_forward), contentDescription = null, tint = Accent, modifier = Modifier.size(17.dp))
                }
                Box(
                    modifier = Modifier.size(32.dp).clickable(enabled = !isLoading, onClick = onCyclePlaybackMode)
                        .semantics {
                            contentDescription = when (playbackMode) {
                                1 -> "乱序播放"
                                2 -> "单曲循环"
                                else -> "顺序播放"
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(
                            when (playbackMode) {
                                1 -> R.drawable.ic_playback_shuffle
                                2 -> R.drawable.ic_playback_repeat_one
                                else -> R.drawable.ic_playback_sequential
                            },
                        ),
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
            Canvas(Modifier.fillMaxWidth().height(3.dp)) {
                val fraction = if (durationMs > 0) {
                    (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                drawLine(
                    color = SoftAccent,
                    start = androidx.compose.ui.geometry.Offset(0f, size.height / 2f),
                    end = androidx.compose.ui.geometry.Offset(size.width, size.height / 2f),
                    strokeWidth = size.height,
                )
                if (fraction > 0f) {
                    drawLine(
                        color = Accent,
                        start = androidx.compose.ui.geometry.Offset(0f, size.height / 2f),
                        end = androidx.compose.ui.geometry.Offset(size.width * fraction, size.height / 2f),
                        strokeWidth = size.height,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NowPlayingSheet(
    song: FlacSiteSong,
    coverUrl: String,
    sourceLabel: String,
    isPlaying: Boolean,
    isLoading: Boolean,
    positionMsProvider: () -> Int,
    durationMs: Int,
    playbackMode: Int,
    originalLyrics: String,
    translatedLyrics: String,
    isLyricsLoading: Boolean,
    showTranslation: Boolean,
    onDismissRequest: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeek: (Int) -> Unit,
    onCyclePlaybackMode: () -> Unit,
    onToggleTranslation: () -> Unit,
    onLocateTrack: () -> Unit,
    onStop: () -> Unit,
) {
    val positionMs = positionMsProvider()
    val initialFraction = if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    var sliderFraction by remember(song.platform, song.id) { mutableFloatStateOf(initialFraction) }
    var isScrubbing by remember(song.platform, song.id) { mutableStateOf(false) }
    LaunchedEffect(positionMs, durationMs, isScrubbing) {
        if (!isScrubbing) {
            sliderFraction = if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
        }
    }
    ModalBottomSheet(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = coverUrl.takeIf { it.isNotBlank() },
                    contentDescription = "当前歌曲封面",
                    placeholder = painterResource(R.drawable.musicmeta_cover),
                    error = painterResource(R.drawable.musicmeta_cover),
                    modifier = Modifier.size(112.dp).clip(RoundedCornerShape(18.dp)),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text("正在播放", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(song.title, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(song.artist, color = SubInk, fontSize = 13.sp)
                    Text("音源：$sourceLabel", color = SubInk, fontSize = 11.sp)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Slider(
                    value = sliderFraction,
                    onValueChange = { fraction ->
                        if (durationMs > 0) {
                            isScrubbing = true
                            sliderFraction = fraction
                        }
                    },
                    onValueChangeFinished = {
                        if (durationMs > 0) onSeek((sliderFraction * durationMs).toInt())
                        isScrubbing = false
                    },
                    enabled = durationMs > 0 && !isLoading,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(formatNowPlayingTime(positionMs), color = SubInk, fontSize = 11.sp)
                    Text(formatNowPlayingTime(durationMs), color = SubInk, fontSize = 11.sp)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPrevious, enabled = !isLoading) {
                    Icon(painterResource(R.drawable.lucide_skip_back), contentDescription = "上一首", tint = Accent)
                }
                Spacer(Modifier.size(12.dp))
                Button(onClick = onTogglePlayPause, enabled = !isLoading) {
                    PlayGlyph(isPlaying = isPlaying, isLoading = isLoading)
                    Spacer(Modifier.size(7.dp))
                    Text(if (isPlaying) "暂停" else "播放")
                }
                Spacer(Modifier.size(12.dp))
                IconButton(onClick = onNext, enabled = !isLoading) {
                    Icon(painterResource(R.drawable.lucide_skip_forward), contentDescription = "下一首", tint = Accent)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = onCyclePlaybackMode) {
                    Icon(
                        painter = painterResource(
                            when (playbackMode) {
                                1 -> R.drawable.ic_playback_shuffle
                                2 -> R.drawable.ic_playback_repeat_one
                                else -> R.drawable.ic_playback_sequential
                            },
                        ),
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.size(7.dp))
                    Text(
                        when (playbackMode) {
                            1 -> "乱序播放"
                            2 -> "单曲循环"
                            else -> "顺序播放"
                        },
                    )
                }
                if (translatedLyrics.isNotBlank()) {
                    OutlinedButton(onClick = onToggleTranslation) {
                        Text(if (showTranslation) "显示原文" else "显示译文")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = onLocateTrack) {
                    Text("定位到歌单 / 本地曲库")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("歌词", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    when {
                        isLyricsLoading -> "正在获取"
                        translatedLyrics.isNotBlank() -> if (showTranslation) "译文" else "原文"
                        originalLyrics.isNotBlank() -> "原文"
                        else -> "暂无"
                    },
                    color = SubInk,
                    fontSize = 11.sp,
                )
            }
            if (isLyricsLoading && originalLyrics.isBlank() && translatedLyrics.isBlank()) {
                Text("正在查找歌词…", modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp), color = SubInk)
            } else {
                LyricsTimeline(
                    originalLyrics = originalLyrics,
                    translatedLyrics = translatedLyrics,
                    positionMs = positionMs,
                    showTranslation = showTranslation,
                    onSeek = onSeek,
                )
            }
            OutlinedButton(
                onClick = onStop,
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
            ) {
                Text("停止播放")
            }
        }
    }
}

private fun formatNowPlayingTime(milliseconds: Int): String {
    val seconds = milliseconds.coerceAtLeast(0) / 1_000
    return (seconds / 60).toString() + ":" + (seconds % 60).toString().padStart(2, '0')
}
