package com.wulinlee.musicmeta.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wulinlee.musicmeta.R
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Accent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Ink
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.PageBackground
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SoftAccent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SurfaceColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainScreenTopBar() {
    CenterAlignedTopAppBar(
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.musicmeta_cover),
                    contentDescription = "音笺应用图标",
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(9.dp)),
                    contentScale = ContentScale.Crop,
                )
                Column(horizontalAlignment = Alignment.Start) {
                    Text("音笺", fontWeight = FontWeight.SemiBold, fontSize = 19.sp)
                    Text("MUSIC META", color = SubInk, fontSize = 9.sp, letterSpacing = 2.sp)
                }
            }
        },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = PageBackground,
            titleContentColor = Ink,
        ),
    )
}

@Composable
internal fun CompactMainNavigationBar(
    currentTab: String,
    onNavigate: (String) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
        color = SurfaceColor,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactNavigationItem(
                selected = currentTab == "playlist",
                label = "歌单",
                glyph = "♫",
                onClick = { onNavigate("playlist") },
                modifier = Modifier.weight(1f),
            )
            CompactNavigationItem(
                selected = currentTab == "local",
                label = "本地",
                glyph = "♪",
                onClick = { onNavigate("local") },
                modifier = Modifier.weight(1f),
            )
            CompactNavigationItem(
                selected = currentTab == "settings",
                label = "设置",
                glyph = "⚙",
                onClick = { onNavigate("settings") },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CompactNavigationItem(
    selected: Boolean,
    label: String,
    glyph: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) SoftAccent else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            glyph,
            color = if (selected) Accent else SubInk,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            color = if (selected) Accent else SubInk,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}
