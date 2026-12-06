package com.wulinlee.musicmeta.ui.screens.playlist

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wulinlee.musicmeta.R
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Accent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Ink
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SurfaceColor

/**
 * Intro header and playlist/search mode input UI.
 *
 * MusicMetaApp remains the owner of all input state, mode switching, preference
 * persistence, help-dialog visibility, project navigation, searching and syncing.
 */
internal fun LazyListScope.playlistInputSections(
    inputMode: String,
    busy: Boolean,
    isSyncing: Boolean,
    manualSearchQuery: String,
    onManualSearchQueryChange: (String) -> Unit,
    playlistInput: String,
    onPlaylistInputChange: (String) -> Unit,
    onInputModeChange: (String) -> Unit,
    onInteractionHelpClick: () -> Unit,
    onOpenProject: () -> Unit,
    onSearchSourceKeyword: () -> Unit,
    onSyncPlaylist: () -> Unit,
    inputModeSwipeModifier: Modifier = Modifier,
) {
    item(key = "intro", contentType = "playlist-intro") {
        PlaylistIntroContent(
            inputMode = inputMode,
            modifier = inputModeSwipeModifier,
            onInteractionHelpClick = onInteractionHelpClick,
            onOpenProject = onOpenProject,
        )
    }

    item(key = "playlist-input", contentType = "playlist-input") {
        PlaylistModeInputContent(
            inputMode = inputMode,
            busy = busy,
            isSyncing = isSyncing,
            manualSearchQuery = manualSearchQuery,
            onManualSearchQueryChange = onManualSearchQueryChange,
            playlistInput = playlistInput,
            onPlaylistInputChange = onPlaylistInputChange,
            onInputModeChange = onInputModeChange,
            onSearchSourceKeyword = onSearchSourceKeyword,
            onSyncPlaylist = onSyncPlaylist,
        )
    }
}

@Composable
private fun PlaylistIntroContent(
    inputMode: String,
    modifier: Modifier = Modifier,
    onInteractionHelpClick: () -> Unit,
    onOpenProject: () -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                if (inputMode == "local") "LOCAL MUSIC" else "PLAYLIST",
                color = Accent,
                fontSize = 11.sp,
                letterSpacing = 2.sp,
                fontWeight = FontWeight.SemiBold,
            )
            IconButton(
                onClick = onInteractionHelpClick,
                modifier = Modifier.size(22.dp).semantics { contentDescription = "交互与使用指南" },
            ) {
                Icon(
                    painter = painterResource(R.drawable.lucide_circle_help),
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                if (inputMode == "local") "管理本地音乐" else "把喜欢的歌，存进音乐库",
                modifier = Modifier.weight(1f),
                color = Ink,
                style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(
                onClick = onOpenProject,
                modifier = Modifier.size(32.dp).semantics { contentDescription = "打开 GitHub 项目主页" },
            ) {
                Image(
                    painter = painterResource(id = R.drawable.github_logo),
                    contentDescription = "GitHub 项目主页",
                    modifier = Modifier.size(23.dp),
                )
            }
        }
        Text(
            if (inputMode == "local") "扫描已授权文件夹 · 使用同一悬浮播放器播放" else "公开歌单免登录 · 保留所选音质与格式 · 封面歌词写入文件",
            color = SubInk,
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun PlaylistModeInputContent(
    inputMode: String,
    busy: Boolean,
    isSyncing: Boolean,
    manualSearchQuery: String,
    onManualSearchQueryChange: (String) -> Unit,
    playlistInput: String,
    onPlaylistInputChange: (String) -> Unit,
    onInputModeChange: (String) -> Unit,
    onSearchSourceKeyword: () -> Unit,
    onSyncPlaylist: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(17.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(
                    selected = inputMode == "playlist",
                    onClick = { onInputModeChange("playlist") },
                    enabled = !busy,
                    label = { Text("公开歌单", fontSize = 12.sp) },
                )
                FilterChip(
                    selected = inputMode == "liked",
                    onClick = { onInputModeChange("liked") },
                    enabled = !busy,
                    label = { Text("红心歌单", fontSize = 12.sp) },
                )
                FilterChip(
                    selected = inputMode == "search",
                    onClick = { onInputModeChange("search") },
                    enabled = !busy,
                    label = { Text("直接搜歌", fontSize = 12.sp) },
                )
            }
            if (inputMode == "search") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = manualSearchQuery,
                        onValueChange = onManualSearchQueryChange,
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("直接搜歌") },
                        placeholder = { Text("输入歌名或歌手") },
                        shape = RoundedCornerShape(15.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearchSourceKeyword() }),
                        enabled = !busy,
                    )
                    OutlinedButton(
                        onClick = { onSearchSourceKeyword() },
                        enabled = !busy && manualSearchQuery.isNotBlank(),
                        shape = RoundedCornerShape(13.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    ) {
                        Text("搜索", fontSize = 12.sp)
                    }
                }
            } else if (inputMode != "local") {
                OutlinedTextField(
                    value = playlistInput,
                    onValueChange = onPlaylistInputChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(if (inputMode == "liked") "网易云用户 ID" else "网易云歌单链接或 ID") },
                    placeholder = { Text(if (inputMode == "liked") "输入你的网易云个人主页 ID" else "粘贴分享链接，或输入纯数字 ID") },
                    shape = RoundedCornerShape(15.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { onSyncPlaylist() }),
                    enabled = !busy,
                )
                Button(
                    onClick = onSyncPlaylist,
                    enabled = !busy && playlistInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(43.dp),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent),
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(17.dp),
                            color = androidx.compose.ui.graphics.Color.White,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.size(9.dp))
                        Text("正在同步")
                    } else {
                        Text(if (inputMode == "liked") "同步我的红心歌单" else "同步公开歌单", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
