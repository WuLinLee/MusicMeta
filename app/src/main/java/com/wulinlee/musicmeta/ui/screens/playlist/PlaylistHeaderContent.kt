package com.wulinlee.musicmeta.ui.screens.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Accent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Ink
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SoftAccent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SurfaceColor

/**
 * Existing playlist summary card, extracted without taking ownership of playlist state.
 * The caller continues to own the playlist and supplies display-only values.
 */
internal fun LazyListScope.playlistHeaderContent(
    coverUrl: String,
    name: String,
    creator: String,
    loadedTrackCount: Int,
    totalTrackCount: Int,
) {
    item(key = "playlist-card", contentType = "playlist-header") {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(15.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                AsyncImage(
                    model = coverUrl.takeIf { it.isNotBlank() },
                    contentDescription = "歌单封面",
                    modifier = Modifier
                        .size(92.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .background(SoftAccent),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        "网易云歌单",
                        color = Accent,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        name,
                        color = Ink,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        creator.ifBlank { "未知创建者" },
                        color = SubInk,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "已载入 $loadedTrackCount / $totalTrackCount 首",
                        color = SubInk,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}
