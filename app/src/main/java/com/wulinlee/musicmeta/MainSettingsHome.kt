package com.wulinlee.musicmeta

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Ink
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk

@Composable
internal fun MainSettingsHome(
    errorClassCount: Int,
    errorOccurrences: Int,
    recentOperationCount: Int,
    statusMessage: String,
    onOpenDownloadSettings: () -> Unit,
    onClearCache: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenDownloadSite: () -> Unit,
    onCopyDiagnostics: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("设置与维护", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = Ink)
        Text("管理音源、下载、存储与应用维护。原有偏好设置保持不变。", fontSize = 13.sp, color = SubInk)
        SettingsAction(
            title = "下载与音源设置",
            description = "API 服务、平台、音质、保存目录、歌词和标签选项",
            onClick = onOpenDownloadSettings,
        )
        SettingsAction(
            title = "下载站会话",
            description = "打开下载站网页并检查可选会话 Cookie",
            onClick = onOpenDownloadSite,
        )
        SettingsAction(
            title = "清理临时缓存",
            description = "仅清理应用临时缓存，不删除歌单、本地曲库缓存或用户下载文件",
            onClick = onClearCache,
        )
        SettingsAction(
            title = "使用指南",
            description = "查看现有手势、播放、队列和下载说明",
            onClick = onOpenGuide,
        )
        Text("诊断", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink)
        Text(
            "错误类型：$errorClassCount · 错误次数：$errorOccurrences · 最近操作：$recentOperationCount 条",
            color = SubInk,
            fontSize = 12.sp,
        )
        SettingsAction(
            title = "复制错误摘要与最近操作轨迹",
            description = "用于排查问题；不会清空诊断记录",
            onClick = onCopyDiagnostics,
        )
        Text("当前状态", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink)
        Text(statusMessage, color = SubInk, fontSize = 12.sp)
    }
}

@Composable
private fun SettingsAction(
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(title, fontWeight = FontWeight.SemiBold, color = Ink)
            Text(description, color = SubInk, fontSize = 11.sp)
        }
    }
}
