package com.wulinlee.musicmeta

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Ink
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SurfaceColor

internal data class PermissionRequirementItem(
    val title: String,
    val description: String,
    val status: String,
    val actionLabel: String,
    val actionEnabled: Boolean,
    val onClick: () -> Unit,
)

@Composable
internal fun MainSettingsHome(
    permissionRequirements: List<PermissionRequirementItem>,
    errorClassCount: Int,
    errorOccurrences: Int,
    recentOperationCount: Int,
    onOpenDownloadSettings: () -> Unit,
    onClearCache: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenDownloadSite: () -> Unit,
    onCopyDiagnostics: () -> Unit,
    onClearDiagnostics: () -> Unit,
) {
    var showPermissionDialog by remember { mutableStateOf(false) }
    var showProviderCapabilitiesDialog by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }
    var diagnosticSnapshot by remember { mutableStateOf(emptyList<RecentOperationEvent>()) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("设置与维护", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Ink)
        Text("管理音源、下载、存储与应用维护。原有偏好设置保持不变。", fontSize = 13.sp, color = SubInk)
        SettingsAction(
            title = "权限需求",
            description = "查看并开启应用实际需要的系统权限、悬浮窗、通知和文件夹授权",
            onClick = { showPermissionDialog = true },
        )
        SettingsAction(
            title = "播放、音源与下载设置",
            description = "原右上角设置中的全部选项：音源平台、音质、悬浮窗、歌词、本地目录、下载与标签",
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
        SettingsAction(
            title = "内置音源能力",
            description = "查看 GD Studio、hi.cn 支持的平台、音质与功能范围",
            onClick = { showProviderCapabilitiesDialog = true },
        )
        Text("诊断", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(15.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    "错误类型：$errorClassCount · 错误次数：$errorOccurrences · 最近操作：$recentOperationCount 条",
                    color = SubInk,
                    fontSize = 12.sp,
                )
                Text(
                    "记录请求路线、网络阶段和耗时；不保存歌曲、地址、请求头或响应内容。",
                    color = SubInk,
                    fontSize = 11.sp,
                )
            }
        }
        SettingsAction(
            title = "复制错误摘要与最近操作轨迹",
            description = "用于排查问题；不会清空诊断记录",
            onClick = onCopyDiagnostics,
        )
        SettingsAction(
            title = "查看最近诊断时间线",
            description = "查看网络阶段、重试和缓存记录；debug 与 preview 同时写入 \$MusicMetaDiag",
            onClick = {
                diagnosticSnapshot = RecentOperationTrace.snapshot()
                showDiagnosticsDialog = true
            },
        )
    }
    if (showDiagnosticsDialog) {
        AlertDialog(
            onDismissRequest = { showDiagnosticsDialog = false },
            title = { Text("最近诊断时间线", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        formatRecentOperationTrace(diagnosticSnapshot),
                        fontSize = 11.sp,
                        color = Ink,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showDiagnosticsDialog = false }) { Text("关闭") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        RecentOperationTrace.clear()
                        diagnosticSnapshot = emptyList()
                        onClearDiagnostics()
                    },
                ) {
                    Text("清空")
                }
            },
            containerColor = SurfaceColor,
        )
    }
    if (showProviderCapabilitiesDialog) {
        AlertDialog(
            onDismissRequest = { showProviderCapabilitiesDialog = false },
            title = { Text("内置音源能力", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                ) {
                    BuiltInProviderCapabilities()
                }
            },
            confirmButton = {
                TextButton(onClick = { showProviderCapabilitiesDialog = false }) { Text("完成") }
            },
            containerColor = SurfaceColor,
        )
    }
    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDialog = false },
            title = { Text("权限需求", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                ) {
                    PermissionRequirements(permissionRequirements) { item ->
                        showPermissionDialog = false
                        item.onClick()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPermissionDialog = false }) { Text("完成") } },
            containerColor = SurfaceColor,
        )
    }
}

@Composable
private fun PermissionRequirements(
    items: List<PermissionRequirementItem>,
    onItemClick: (PermissionRequirementItem) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "这里只列出应用实际用到的权限。缺少权限时可从这里开启；不会自动申请。",
            fontSize = 12.sp,
            color = SubInk,
        )
        items.forEachIndexed { index, item ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = item.actionEnabled, onClick = { onItemClick(item) })
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        item.title,
                        modifier = Modifier.weight(1f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                    )
                    Text(
                        item.status,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (item.actionEnabled) SubInk else Ink,
                    )
                }
                Text(item.description, fontSize = 11.sp, color = SubInk)
                Text(
                    item.actionLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (item.actionEnabled) Ink else SubInk,
                )
            }
            if (index != items.lastIndex) {
                androidx.compose.foundation.layout.Spacer(
                    Modifier.fillMaxWidth().height(1.dp).background(
                        com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Hairline,
                    ),
                )
            }
        }
        Text(
            "管理所有文件权限：当前不需要开启。音乐库通过系统音频权限、MediaStore 和你选择的文件夹访问；下载目录使用 MediaStore 或文件夹授权。编辑歌曲标签时，系统会按操作单独确认写入。",
            fontSize = 11.sp,
            color = SubInk,
        )
    }
}

@Composable
private fun BuiltInProviderCapabilities() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "以下是应用内置适配器声明的能力，不代表每首歌曲或上游服务此刻都能提供对应内容。",
            fontSize = 12.sp,
            color = SubInk,
        )
        ProviderCapabilitySummary(BuiltInProviderDescriptors.gdStudio)
        androidx.compose.foundation.layout.Spacer(
            Modifier.fillMaxWidth().height(1.dp).background(
                com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Hairline,
            ),
        )
        ProviderCapabilitySummary(BuiltInProviderDescriptors.hiCn)
        Text(
            "远程音源规则：未启用。当前没有配置生产签名公钥和远程主机白名单，因此不接受任何远程规则。",
            fontSize = 12.sp,
            color = SubInk,
        )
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
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(title, fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 13.sp)
            Text(description, color = SubInk, fontSize = 10.sp)
        }
    }
}
