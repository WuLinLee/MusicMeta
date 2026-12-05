package com.wulinlee.musicmeta

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun BatchSelectionToolbar(
    title: String,
    selectedCount: Int,
    visibleCount: Int,
    isRunning: Boolean,
    progressMessage: String?,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    onExit: () -> Unit,
    onBatchDownload: (() -> Unit)? = null,
    onBatchTagWrite: (() -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("$title · 已选 $selectedCount / 当前列表 $visibleCount", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = onExit, enabled = !isRunning) { Text("退出多选") }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(onClick = onSelectAll, enabled = !isRunning) { Text("全选当前列表") }
            OutlinedButton(onClick = onClear, enabled = !isRunning && selectedCount > 0) { Text("清空选择") }
            when {
                isRunning && onCancel != null -> Button(onClick = onCancel) { Text("取消任务") }
                onBatchDownload != null -> Button(onClick = onBatchDownload, enabled = selectedCount > 0) { Text("批量下载") }
                onBatchTagWrite != null -> Button(onClick = onBatchTagWrite, enabled = selectedCount > 0) { Text("批量补全标签") }
            }
        }
        if (isRunning && !progressMessage.isNullOrBlank()) {
            Text(progressMessage, fontSize = 11.sp)
        }
    }
}

@Composable
internal fun DownloadBatchResultsDialog(
    state: DownloadBatchUiState,
    onDismiss: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!state.isRunning) onDismiss() },
        title = { Text(if (state.isRunning) "批量下载进行中" else "批量下载结果") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text("进度：${state.completed} / ${state.total}")
                state.results.forEach { result ->
                    Text(
                        "${batchStatusLabel(result.status)} · ${result.title}\n${result.message}",
                        fontSize = 12.sp,
                    )
                }
            }
        },
        confirmButton = {
            if (state.isRunning) TextButton(onClick = onCancel) { Text("取消剩余任务") }
            else TextButton(onClick = onDismiss) { Text("完成") }
        },
        dismissButton = {
            if (!state.isRunning) {
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        },
    )
}

@Composable
internal fun LocalTagBatchConfirmationDialog(
    targetFolder: String,
    tracks: List<LocalAudioTrack>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("确认批量补全标签") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("目标位置：$targetFolder", fontWeight = FontWeight.SemiBold)
                Text("将处理 ${tracks.size} 个当前已选中的本地音频文件：")
                tracks.forEachIndexed { index, track ->
                    Text("${index + 1}. ${track.title} · ${track.artist}", fontSize = 11.sp)
                }
                Text("写入内容与覆盖风险", fontWeight = FontWeight.SemiBold)
                Text("• 先复制到应用私有临时文件，再在副本中补全标签。")
                Text("• 可能替换文件内已有的标题、艺人、专辑、嵌入歌词和封面。")
                Text("• 音频内容不会重新编码；只有标签写入成功才会尝试替换原文件。")
                Text("• 若系统不授予写权限、格式不支持或无法安全恢复，项目会跳过/失败并显示原因。")
                Text("• SAF 可能要求重新选择同一个文件夹以取得写权限；MediaStore 会弹出系统写入授权。")
            }
        },
        confirmButton = { Button(onClick = onConfirm) { Text("确认并申请写入权限") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
internal fun LocalTagBatchResultsDialog(
    results: List<LocalTagBatchItemResult>,
    isRunning: Boolean,
    completed: Int,
    total: Int,
    onDismiss: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!isRunning) onDismiss() },
        title = { Text(if (isRunning) "批量标签补全进行中" else "批量标签补全结果") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text("进度：$completed / $total")
                results.forEach { result ->
                    Text(
                        "${tagStatusLabel(result.status)} · ${result.title}\n${result.message}" +
                            (result.recoveryPath?.let { "\n备份：$it" } ?: ""),
                        fontSize = 12.sp,
                    )
                }
            }
        },
        confirmButton = {
            if (isRunning) TextButton(onClick = onCancel) { Text("取消剩余任务") }
            else TextButton(onClick = onDismiss) { Text("完成") }
        },
        dismissButton = {
            if (!isRunning) {
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        },
    )
}

private fun batchStatusLabel(status: DownloadBatchStatus): String = when (status) {
    DownloadBatchStatus.QUEUED -> "排队中"
    DownloadBatchStatus.RUNNING -> "进行中"
    DownloadBatchStatus.SUCCESS -> "成功"
    DownloadBatchStatus.SKIPPED -> "跳过"
    DownloadBatchStatus.FAILED -> "失败"
    DownloadBatchStatus.CANCELED -> "已取消"
}

private fun tagStatusLabel(status: LocalTagBatchStatus): String = when (status) {
    LocalTagBatchStatus.SUCCESS -> "成功"
    LocalTagBatchStatus.SKIPPED -> "跳过"
    LocalTagBatchStatus.FAILED -> "失败"
    LocalTagBatchStatus.CANCELED -> "已取消"
}
