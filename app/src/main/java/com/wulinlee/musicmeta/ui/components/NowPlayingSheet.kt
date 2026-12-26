package com.wulinlee.musicmeta

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import coil.compose.AsyncImage
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Accent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Ink
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.PageBackground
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 9.dp, top = 7.dp, end = 5.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            AsyncImage(
                model = coverUrl.takeIf { it.isNotBlank() },
                contentDescription = "正在播放封面",
                placeholder = painterResource(R.drawable.musicmeta_cover),
                error = painterResource(R.drawable.musicmeta_cover),
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    song.title,
                    color = Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    song.artist,
                    color = SubInk,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    formatNowPlayingTime(positionMs) + " / " + formatNowPlayingTime(durationMs),
                    color = SubInk,
                    fontSize = 9.sp,
                )
            }
            MiniPlayerIcon("上一首", !isLoading, onPrevious) {
                Icon(
                    painterResource(R.drawable.lucide_skip_back),
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            MiniPlayerIcon(if (isPlaying) "暂停播放" else "继续播放", !isLoading, onTogglePlayPause) {
                PlayGlyph(isPlaying = isPlaying, isLoading = isLoading)
            }
            MiniPlayerIcon("下一首", !isLoading, onNext) {
                Icon(
                    painterResource(R.drawable.lucide_skip_forward),
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            MiniPlayerIcon(playbackModeDescription(playbackMode), !isLoading, onCyclePlaybackMode) {
                Icon(
                    painterResource(playbackModeIcon(playbackMode)),
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

@Composable
private fun MiniPlayerIcon(
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier.size(30.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        content()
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
) {
    val positionMs = positionMsProvider()
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        containerColor = PageBackground,
        contentColor = Ink,
        scrimColor = Color.Black.copy(alpha = 0.48f),
        tonalElevation = 0.dp,
        dragHandle = { BottomSheetDefaults.DragHandle(color = SubInk) },
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .fillMaxHeight()
                .padding(horizontal = 24.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = coverUrl.takeIf { it.isNotBlank() },
                    contentDescription = "当前歌曲封面",
                    placeholder = painterResource(R.drawable.musicmeta_cover),
                    error = painterResource(R.drawable.musicmeta_cover),
                    modifier = Modifier.size(88.dp).clip(RoundedCornerShape(13.dp)),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text("正在播放", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        Text("·", color = SubInk, fontSize = 11.sp)
                        Text(
                            sourceLabel,
                            color = SubInk,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        song.title,
                        color = Ink,
                        fontSize = 17.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        song.artist,
                        color = SubInk,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    formatNowPlayingTime(positionMs),
                    modifier = Modifier.width(34.dp),
                    color = SubInk,
                    fontSize = 9.sp,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                )
                NowPlayingProgressTrack(
                    positionMs = positionMs,
                    durationMs = durationMs,
                    enabled = !isLoading,
                    onSeek = onSeek,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    formatNowPlayingTime(durationMs),
                    modifier = Modifier.width(34.dp),
                    color = SubInk,
                    fontSize = 9.sp,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }

            // Five essential controls share one compact row, in the order requested.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerIconButton(
                    playbackModeDescription(playbackMode),
                    onClick = onCyclePlaybackMode,
                    size = 40.dp,
                ) {
                    Icon(
                        painterResource(playbackModeIcon(playbackMode)),
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
                PlayerIconButton("上一首", enabled = !isLoading, onClick = onPrevious, size = 42.dp) {
                    Icon(
                        painterResource(R.drawable.lucide_skip_back),
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(21.dp),
                    )
                }
                PlayerIconButton(
                    if (isPlaying) "暂停播放" else "继续播放",
                    enabled = !isLoading,
                    onClick = onTogglePlayPause,
                    size = 46.dp,
                ) {
                    Icon(
                        painterResource(if (isPlaying) R.drawable.lucide_pause else R.drawable.lucide_play),
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(25.dp),
                    )
                }
                PlayerIconButton("下一首", enabled = !isLoading, onClick = onNext, size = 42.dp) {
                    Icon(
                        painterResource(R.drawable.lucide_skip_forward),
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(21.dp),
                    )
                }
                PlayerIconButton("定位当前歌曲所在列表", onClick = onLocateTrack, size = 40.dp) {
                    Icon(
                        painterResource(R.drawable.lucide_locate_fixed),
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("歌词", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text(
                    when {
                        isLyricsLoading -> "正在获取"
                        translatedLyrics.isNotBlank() -> if (showTranslation) "译文" else "原文"
                        originalLyrics.isNotBlank() -> "原文"
                        else -> "暂无"
                    },
                    color = SubInk,
                    fontSize = 10.sp,
                )
                if (translatedLyrics.isNotBlank()) {
                    PlayerIconButton(
                        if (showTranslation) "切换到原文" else "切换到译文",
                        onClick = onToggleTranslation,
                        size = 38.dp,
                    ) {
                        Icon(
                            painterResource(R.drawable.lucide_languages),
                            contentDescription = null,
                            tint = Accent,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
            if (isLyricsLoading && originalLyrics.isBlank() && translatedLyrics.isBlank()) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "正在查找歌词…",
                        color = SubInk,
                        fontSize = 12.sp,
                    )
                }
            } else {
                LyricsTimeline(
                    originalLyrics = originalLyrics,
                    translatedLyrics = translatedLyrics,
                    positionMs = positionMs,
                    showTranslation = showTranslation,
                    onSeek = onSeek,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun PlayerIconButton(
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp = 44.dp,
    content: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(size).semantics { contentDescription = description },
    ) {
        content()
    }
}

@Composable
private fun NowPlayingProgressTrack(
    positionMs: Int,
    durationMs: Int,
    enabled: Boolean,
    onSeek: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var previewPositionMs by remember(durationMs) {
        mutableIntStateOf(positionMs.coerceIn(0, durationMs.coerceAtLeast(0)))
    }
    var isScrubbing by remember(durationMs) { mutableStateOf(false) }
    LaunchedEffect(positionMs, durationMs, isScrubbing) {
        if (!isScrubbing) {
            previewPositionMs = positionMs.coerceIn(0, durationMs.coerceAtLeast(0))
        }
    }
    val visiblePosition = if (isScrubbing) previewPositionMs else positionMs
    val fraction = if (durationMs > 0) {
        (visiblePosition.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Box(
        modifier = modifier.height(24.dp)
            .semantics { contentDescription = "播放进度，可点击或拖动定位" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(24.dp)
                .pointerInput(durationMs, enabled, onSeek) {
                    if (enabled && durationMs > 0) {
                        detectTapGestures { offset ->
                            val target = (
                                (offset.x / size.width.toFloat().coerceAtLeast(1f))
                                    .coerceIn(0f, 1f) * durationMs
                            ).toInt()
                            previewPositionMs = target
                            onSeek(target)
                        }
                    }
                }
                .pointerInput(durationMs, enabled, onSeek) {
                    if (enabled && durationMs > 0) {
                        fun positionAt(x: Float): Int =
                            ((x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f) * durationMs).toInt()

                        detectDragGestures(
                            onDragStart = { offset ->
                                isScrubbing = true
                                previewPositionMs = positionAt(offset.x)
                            },
                            onDragEnd = {
                                onSeek(previewPositionMs)
                                isScrubbing = false
                            },
                            onDragCancel = { isScrubbing = false },
                        ) { change, _ ->
                            change.consume()
                            isScrubbing = true
                            previewPositionMs = positionAt(change.position.x)
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxWidth().height(4.5.dp)) {
                val centerY = size.height / 2f
                drawLine(
                    color = SoftAccent,
                    start = Offset(0f, centerY),
                    end = Offset(size.width, centerY),
                    strokeWidth = size.height,
                    cap = StrokeCap.Round,
                )
                if (fraction > 0f) {
                    drawLine(
                        color = Accent,
                        start = Offset(0f, centerY),
                        end = Offset(size.width * fraction, centerY),
                        strokeWidth = size.height,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}

private fun playbackModeDescription(playbackMode: Int): String = when (playbackMode) {
    1 -> "乱序播放"
    2 -> "单曲循环"
    else -> "顺序播放"
}

private fun playbackModeIcon(playbackMode: Int): Int = when (playbackMode) {
    1 -> R.drawable.ic_playback_shuffle
    2 -> R.drawable.ic_playback_repeat_one
    else -> R.drawable.ic_playback_sequential
}

private fun formatNowPlayingTime(milliseconds: Int): String {
    val seconds = milliseconds.coerceAtLeast(0) / 1_000
    return (seconds / 60).toString() + ":" + (seconds % 60).toString().padStart(2, '0')
}
