package com.wulinlee.musicmeta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.wulinlee.musicmeta.R
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Accent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Ink
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SoftAccent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SurfaceColor

private val TrackRowShape = RoundedCornerShape(14.dp)
private val TrackCoverShape = RoundedCornerShape(10.dp)

/**
 * Single visual source for playlist and local-library tracks. Data and actions stay owned
 * by the calling screen; cover, typography, spacing and action sizing remain identical.
 */
@Composable
internal fun MusicTrackRow(
    title: String,
    artists: String,
    album: String,
    coverUrl: String,
    busy: Boolean,
    onQueueNext: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    onFindSource: (() -> Unit)? = null,
    onPlay: (() -> Unit)? = null,
    highlightLabel: String? = null,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelection: () -> Unit = {},
    onRowClick: (() -> Unit)? = null,
    playActionDescription: String = "播放歌曲",
    isPlaying: Boolean = false,
) {
    val context = LocalContext.current
    val coverRequest = remember(context, coverUrl) {
        ImageRequest.Builder(context)
            .data(coverUrl.takeIf { it.isNotBlank() })
            .size(128, 128)
            .crossfade(false)
            .build()
    }
    val coverPainter = painterResource(R.drawable.musicmeta_cover)
    val subtitle = remember(artists, album) {
        listOf(artists, album).filter { it.isNotBlank() }.joinToString(" · ")
    }
    val rowClickModifier = onRowClick?.let { action ->
        Modifier.clickable(enabled = !busy && !selectionMode, onClick = action)
    } ?: Modifier
    Surface(
        modifier = Modifier.fillMaxWidth()
            .then(if (highlightLabel != null) Modifier.border(1.5.dp, Accent, TrackRowShape) else Modifier)
            .then(rowClickModifier),
        shape = TrackRowShape,
        color = if (isSelected || highlightLabel != null) SoftAccent else SurfaceColor,
        tonalElevation = if (isSelected || highlightLabel != null) 2.dp else 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (selectionMode) {
                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelection() })
            }
            val coverClickModifier = onQueueNext?.let { action ->
                Modifier.clickable(enabled = !busy && !selectionMode, onClick = action)
            } ?: Modifier
            AsyncImage(
                model = coverRequest,
                contentDescription = if (onQueueNext != null) "歌曲封面；点击加入下一首" else "歌曲封面",
                placeholder = coverPainter,
                error = coverPainter,
                modifier = Modifier.size(46.dp)
                    .clip(TrackCoverShape)
                    .background(SoftAccent)
                    .then(coverClickModifier),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    title,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    color = SubInk,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (highlightLabel != null) {
                    Text(highlightLabel, color = Accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (!selectionMode) {
                if (onCopy != null) {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.size(28.dp).semantics { contentDescription = "复制歌曲名和艺人" },
                    ) {
                        Icon(painterResource(R.drawable.lucide_copy), contentDescription = null, tint = SubInk, modifier = Modifier.size(16.dp))
                    }
                }
                if (onFindSource != null) {
                    IconButton(
                        onClick = onFindSource,
                        enabled = !busy,
                        modifier = Modifier.size(28.dp).semantics { contentDescription = "找音源" },
                    ) {
                        Icon(painterResource(R.drawable.lucide_search), contentDescription = null, tint = SubInk, modifier = Modifier.size(16.dp))
                    }
                }
                if (onPlay != null) {
                    IconButton(
                        onClick = onPlay,
                        enabled = !busy,
                        modifier = Modifier.size(28.dp).semantics { contentDescription = playActionDescription },
                    ) {
                        Icon(
                            painter = painterResource(if (isPlaying) R.drawable.lucide_pause else R.drawable.lucide_play),
                            contentDescription = null,
                            tint = Accent,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
        }
    }
}
