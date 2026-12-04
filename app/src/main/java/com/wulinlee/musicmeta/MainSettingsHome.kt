package com.wulinlee.musicmeta

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Ink
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SurfaceColor

@Composable
internal fun MainSettingsHome(
    errorClassCount: Int,
    errorOccurrences: Int,
    recentOperationCount: Int,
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
        BuiltInProviderCapabilities()
        Text("诊断", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    "错误类型：$errorClassCount · 错误次数：$errorOccurrences · 最近操作：$recentOperationCount 条",
                    color = SubInk,
                    fontSize = 12.sp,
                )
                Text(
                    "问题提示会临时显示在屏幕底部；复制的诊断记录仍保留完整操作轨迹。",
                    color = SubInk,
                    fontSize = 11.sp,
                )
                SettingsAction(
                    title = "复制错误摘要与最近操作轨迹",
                    description = "用于排查问题；不会清空诊断记录",
                    onClick = onCopyDiagnostics,
                )
            }
        }
    }
}

@Composable
private fun BuiltInProviderCapabilities() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text("内置音源能力", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Text(
                "以下是应用内置适配器声明的能力，不代表每首歌曲或上游服务此刻都能提供对应内容。",
                fontSize = 12.sp,
                color = SubInk,
            )
            ProviderCapabilitySummary(BuiltInProviderDescriptors.gdStudio)
            ProviderCapabilitySummary(BuiltInProviderDescriptors.hiCn)
            Text(
                "远程音源规则：未启用。当前没有配置生产签名公钥和远程主机白名单，因此不接受任何远程规则。",
                fontSize = 12.sp,
                color = SubInk,
            )
        }
    }
}

@Composable
private fun ProviderCapabilitySummary(descriptor: ProviderDescriptor) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(descriptor.displayName, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ink)
        Text("Provider ID：${descriptor.id}", fontSize = 11.sp, color = SubInk)
        Text(
            "平台：${descriptor.supportedPlatforms.joinToString("、") { it.displayName }}",
            fontSize = 11.sp,
            color = SubInk,
        )
        Text(
            "音质：${descriptor.supportedQualities.sortedBy { it.ordinal }.joinToString("、") { it.label }}",
            fontSize = 11.sp,
            color = SubInk,
        )
        Text(
            "能力：${descriptor.capabilities.sortedBy { it.ordinal }.joinToString("、") { it.settingsLabel() }}",
            fontSize = 11.sp,
            color = SubInk,
        )
        Text("会话：${descriptor.sessionPolicy.settingsLabel()}", fontSize = 11.sp, color = SubInk)
        Text("上游授权：未核实；在获得明确授权前按非商业用途处理。", fontSize = 11.sp, color = SubInk)
    }
}

private fun ProviderCapability.settingsLabel(): String = when (this) {
    ProviderCapability.SEARCH -> "搜索"
    ProviderCapability.PREVIEW_URL -> "试听地址"
    ProviderCapability.DOWNLOAD_URL -> "下载地址"
    ProviderCapability.COVER_URL -> "封面"
    ProviderCapability.LYRICS -> "歌词"
}

private fun ProviderSessionPolicy.settingsLabel(): String = when (this) {
    ProviderSessionPolicy.NONE -> "不使用网页 Cookie"
    ProviderSessionPolicy.OPTIONAL_WEBVIEW_COOKIE -> "可选 WebView Cookie"
    ProviderSessionPolicy.REQUIRED_WEBVIEW_COOKIE -> "需要 WebView Cookie"
}

@Composable
private fun SettingsAction(
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp, pressedElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(title, fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 14.sp)
            Text(description, color = SubInk, fontSize = 11.sp)
        }
    }
}
