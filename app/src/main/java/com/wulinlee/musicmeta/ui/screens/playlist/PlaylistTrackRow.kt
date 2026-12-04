package com.wulinlee.musicmeta.ui.screens.playlist

import com.wulinlee.musicmeta.CopyGlyph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.wulinlee.musicmeta.MusicTrack
import com.wulinlee.musicmeta.R
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Accent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Ink
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SoftAccent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SurfaceColor

/**
 * Playlist track row presentation extracted from MusicMetaApp.
 *
 * The parent still owns the selected track, busy state and all actions;
 * this component only renders the row and forwards the original callbacks.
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
    val rowShape = RoundedCornerShape(14.dp)
    Surface(
        modifier = Modifier.fillMaxWidth()
            .then(if (highlightLabel != null) Modifier.border(1.5.dp, Accent, rowShape) else Modifier)
            .pointerInput(track.id, selectionMode) {
                detectTapGestures(
                    onTap = { if (selectionMode) onToggleSelection() },
                    onLongPress = { if (selectionMode) onToggleSelection() else onEnterSelection() },
                )
            },
        shape = rowShape,
        color = if (isSelected || highlightLabel != null) SoftAccent else SurfaceColor,
        tonalElevation = if (isSelected || highlightLabel != null) 2.dp else 1.dp,
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (selectionMode) {
                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelection() })
            }
            AsyncImage(
                model = track.coverUrl.takeIf { it.isNotBlank() },
                contentDescription = "歌曲封面；点击加入下一首",
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SoftAccent)
                    .clickable(enabled = !busy && !selectionMode, onClick = onQueueNext),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    track.title,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOf(track.artists, track.album).filter { it.isNotBlank() }.joinToString(" · "),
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
                IconButton(
                    onClick = onCopy,
                    modifier = Modifier.size(28.dp).semantics { contentDescription = "复制歌曲名和艺人" },
                ) {
                    Icon(painterResource(R.drawable.lucide_copy), contentDescription = null, tint = SubInk, modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = onFindSource,
                    enabled = !busy,
                    modifier = Modifier.size(28.dp).semantics { contentDescription = "找音源" },
                ) {
                    Icon(painterResource(R.drawable.lucide_search), contentDescription = null, tint = SubInk, modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = onFindAndPlay,
                    enabled = !busy,
                    modifier = Modifier.size(28.dp).semantics {
                        contentDescription = "查找并播放第一个匹配音源"
                    },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.lucide_play),
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}
