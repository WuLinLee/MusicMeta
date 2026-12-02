package com.wulinlee.musicmeta.ui.components

import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Dialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import com.wulinlee.musicmeta.MusicSourceConfig
import com.wulinlee.musicmeta.R
import com.wulinlee.musicmeta.floatingLyricsFontSizeFromSlider
import com.wulinlee.musicmeta.floatingLyricsFontSliderPosition
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Accent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Ink
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SurfaceColor

@Composable
internal fun DownloadSettingsDialog(
    sourceProvider: String,
    flacPlatform: String,
    selectedQuality: String,
    floatingLyricsExpandedByDefault: Boolean,
    floatingLyricsTranslatedByDefault: Boolean,
    floatingLyricsFontSizeSp: Float,
    localMusicFolderName: String,
    isScanningLocalMusic: Boolean,
    destinationFolderName: String,
    namingFormat: String,
    folderRule: String,
    downloadLyrics: Boolean,
    writeAudioTags: Boolean,
    saveTranslatedLyrics: Boolean,
    saveRomanizationLyrics: Boolean,
    saveWordByWordLyrics: Boolean,
    busy: Boolean,
    onDismissRequest: () -> Unit,
    onSourceProviderChange: (String) -> Unit,
    onSourcePlatformChange: (String) -> Unit,
    onQualityChange: (String) -> Unit,
    onFloatingLyricsExpandedChange: (Boolean) -> Unit,
    onFloatingLyricsTranslatedChange: (Boolean) -> Unit,
    onFloatingLyricsFontSizeChange: (Float) -> Unit,
    onChooseLocalMusicFolder: () -> Unit,
    onScanLocalMusic: () -> Unit,
    onChooseDownloadFolder: () -> Unit,
    onNamingFormatChange: (String) -> Unit,
    onOpenClearCacheConfirm: () -> Unit,
    onFolderRuleChange: (String) -> Unit,
    onDownloadLyricsChange: (Boolean) -> Unit,
    onWriteAudioTagsChange: (Boolean) -> Unit,
    onSaveTranslatedLyricsChange: (Boolean) -> Unit,
    onSaveRomanizationLyricsChange: (Boolean) -> Unit,
    onSaveWordByWordLyricsChange: (Boolean) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("设置与维护", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 570.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("音源服务（主 API）", fontWeight = FontWeight.SemiBold, color = Ink)
                Text(
                    "所选 API 服务会用于搜索、试听和下载。若服务失败会提示切换，不会悄悄改用另一家 API。",
                    color = SubInk,
                    fontSize = 11.sp,
                )
                listOf(
                    MusicSourceConfig.BACKEND_GD_STUDIO to "GD Studio API",
                    MusicSourceConfig.BACKEND_FLAC_SITE to "flac.music.hi.cn",
                ).forEach { (value, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = sourceProvider == value,
                            onClick = { onSourceProviderChange(value) },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(label, color = Ink, fontSize = 13.sp)
                            Text(
                                if (value == MusicSourceConfig.BACKEND_GD_STUDIO)
                                    "多平台参数；可用性由服务端动态决定"
                                else
                                    "当前适配网易云、酷我",
                                color = SubInk,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
                Text("次级音乐源", fontWeight = FontWeight.SemiBold, color = Ink)
                MusicSourceConfig.platformsFor(sourceProvider).chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { option ->
                            Row(
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                    .clickable { onSourcePlatformChange(option.id) }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = flacPlatform == option.id,
                                    onClick = { onSourcePlatformChange(option.id) },
                                )
                                Text(option.label, color = Ink, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                Text(
                    if (sourceProvider == MusicSourceConfig.BACKEND_GD_STUDIO)
                        "默认使用 GD Studio 的 netease。文档列出的参数不代表所有源都始终开放；当前可用源以服务端为准。GD Studio 要求注明出处并遵守非商业使用限制。"
                    else
                        "flac.music.hi.cn 当前只适配网易云和酷我。若搜索或下载失败，可在此切换 API 服务入口。",
                    color = SubInk,
                    fontSize = 11.sp,
                )
                Text("默认音质", fontWeight = FontWeight.SemiBold, color = Ink)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = selectedQuality == "128k", onClick = { onQualityChange("128k") }, label = { Text("MP3 128k") })
                    FilterChip(selected = selectedQuality == "320k", onClick = { onQualityChange("320k") }, label = { Text("MP3 320k") })
                    FilterChip(selected = selectedQuality == "FLAC", onClick = { onQualityChange("FLAC") }, label = { Text("FLAC") })
                }
                Text("悬浮窗默认行为", fontWeight = FontWeight.SemiBold, color = Ink)
                DownloadSettingSwitchRow(
                    title = "悬浮窗左栏默认展开",
                    summary = "默认显示歌词栏；播放下一首时保留当前展开状态",
                    checked = floatingLyricsExpandedByDefault,
                    onCheckedChange = onFloatingLyricsExpandedChange,
                )
                DownloadSettingSwitchRow(
                    title = "优先显示翻译歌词",
                    summary = "本地与在线歌曲通用；有译文时优先显示，仍可点击歌词手动切换",
                    checked = floatingLyricsTranslatedByDefault,
                    onCheckedChange = onFloatingLyricsTranslatedChange,
                )
                Text("悬浮窗歌词字体大小", fontWeight = FontWeight.SemiBold, color = Ink)
                Text(String.format("%.2f sp", floatingLyricsFontSizeSp), color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Slider(
                    value = floatingLyricsFontSliderPosition(floatingLyricsFontSizeSp),
                    onValueChange = { progress -> onFloatingLyricsFontSizeChange(floatingLyricsFontSizeFromSlider(progress)) },
                    valueRange = 0f..1f,
                    steps = 9,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("较小 · 0.5×", color = SubInk, fontSize = 10.sp)
                    Text("默认 · 1×", color = SubInk, fontSize = 10.sp)
                    Text("较大 · 2×", color = SubInk, fontSize = 10.sp)
                }
                Text("滑块正中间是默认字号，左右两端分别为默认值的一半和两倍。设置会立即应用并自动保存。", color = SubInk, fontSize = 11.sp, lineHeight = 16.sp)
                Text("本地音乐文件夹", fontWeight = FontWeight.SemiBold, color = Ink)
                Text(localMusicFolderName, color = SubInk, fontSize = 12.sp)
                OutlinedButton(onClick = onChooseLocalMusicFolder, modifier = Modifier.fillMaxWidth()) {
                    Text("选择本地音乐文件夹")
                }
                OutlinedButton(onClick = onScanLocalMusic, enabled = !isScanningLocalMusic, modifier = Modifier.fillMaxWidth()) {
                    Text("重新扫描本地音乐")
                }
                Text("下载目录", fontWeight = FontWeight.SemiBold, color = Ink)
                Text(destinationFolderName, color = SubInk, fontSize = 12.sp)
                OutlinedButton(
                    onClick = onChooseDownloadFolder,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("选择下载目录") }
                Text("文件命名", fontWeight = FontWeight.SemiBold, color = Ink)
                listOf(
                    "song_title" to "仅歌曲名",
                    "song_artist" to "歌曲名 - 艺术家（默认）",
                    "artist_song" to "艺术家 - 歌曲名",
                    "song_artist_quality" to "歌曲名 - 艺术家 [音质]",
                    "artist_song_quality" to "艺术家 - 歌曲名 [音质]",
                ).forEach { (value, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = namingFormat == value,
                            onClick = { onNamingFormatChange(value) },
                        )
                        Text(label, color = Ink, fontSize = 13.sp)
                    }
                }
                Text("缓存与维护", fontWeight = FontWeight.SemiBold, color = Ink)
                OutlinedButton(
                    onClick = onOpenClearCacheConfirm,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("一键清除临时缓存") }
                Text(
                    "只清理临时文件与图片缓存；不会删除已下载歌曲、已保存歌单、本地扫描结果或设置。",
                    color = SubInk,
                    fontSize = 11.sp,
                )
                Text("下载文件夹规则", fontWeight = FontWeight.SemiBold, color = Ink)
                listOf(
                    "none" to "不使用",
                    "playlist" to "按歌单名称",
                    "artist" to "按歌手名称",
                    "album" to "按专辑名称",
                    "artist_album" to "歌手 - 专辑",
                ).forEach { (value, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = folderRule == value,
                            onClick = { onFolderRuleChange(value) },
                        )
                        Text(label, color = Ink, fontSize = 13.sp)
                    }
                }
                DownloadSettingSwitchRow(
                    title = "下载歌词",
                    summary = "歌曲旁边额外保存 .lrc 歌词文件",
                    checked = downloadLyrics,
                    onCheckedChange = onDownloadLyricsChange,
                )
                DownloadSettingSwitchRow(
                    title = "写入音频标签",
                    summary = "写入歌曲名、歌手、专辑与可用封面",
                    checked = writeAudioTags,
                    onCheckedChange = onWriteAudioTagsChange,
                )
                DownloadSettingSwitchRow(
                    title = "保存歌词翻译",
                    summary = "歌词有翻译时一并保存",
                    checked = saveTranslatedLyrics,
                    onCheckedChange = onSaveTranslatedLyricsChange,
                )
                DownloadSettingSwitchRow(
                    title = "保存歌词罗马音",
                    summary = "歌词接口提供罗马音时一并保存",
                    checked = saveRomanizationLyrics,
                    onCheckedChange = onSaveRomanizationLyricsChange,
                )
                DownloadSettingSwitchRow(
                    title = "保存逐字歌词",
                    summary = "优先使用逐字歌词；没有时自动回退普通歌词",
                    checked = saveWordByWordLyrics,
                    onCheckedChange = onSaveWordByWordLyricsChange,
                )
                Text(
                    "说明：当前音源只提供 MP3 / FLAC 选项，未提供 Hachimi 的 AI 增强音质筛选，因此不会显示一个无效开关。",
                    color = SubInk,
                    fontSize = 11.sp,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text("完成", color = Accent)
            }
        },
        containerColor = SurfaceColor,
    )
}

@Composable
internal fun InteractionHelpDialog(onDismissRequest: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("交互与使用指南", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Text("LOCAL MUSIC｜本地音乐", fontWeight = FontWeight.SemiBold)
                Text("点歌曲行开始播放；长按歌曲行可复制歌曲名和艺人。排序按钮可在修改时间新到旧、旧到新、A–Z 之间循环。首次使用请扫描本地音乐，或在「设置与维护」中选择有权限访问的音乐文件夹。")
                Text("PLAYLIST｜公开歌单与红心歌单", fontWeight = FontWeight.SemiBold)
                Text("公开歌单粘贴网易云分享链接或歌单 ID；红心歌单需要网易云用户 ID。点歌单中的歌曲封面会把曲目排到下一首；若当前没有歌曲播放，则会直接开始播放。")
                Text("直接搜歌与音源", fontWeight = FontWeight.SemiBold)
                Text("直接搜歌可按歌曲名查询候选版本。点「找音源」查看并核对候选；点播放图标会尝试播放第一个匹配结果。下载前请检查歌曲名、艺人和版本，避免选到翻唱或现场版。")
                Text("悬浮播放器手势", fontWeight = FontWeight.SemiBold)
                Text("单击封面：播放 / 暂停。双击封面：展开 / 收起歌词栏。长按封面或歌词正文满 5 秒：彻底关闭音笺、停止播放并退出最近任务。拖动封面或歌词卡片：移动悬浮播放器。")
                Text("画圈定位：在可拖动区域连续画圈（至少约三整圈，并累计足够移动距离）会打开音笺并尝试定位当前播放曲目。")
                Text("彻底关闭只清理音笺自身：释放播放器、关闭系统媒体服务与通知并移除音笺任务，不会结束其他应用。")
                Text("侧边上 / 下箭头：切换上一首 / 下一首。点击歌词正文：在已加载的原文 / 译文间切换；拖动进度条可跳转播放位置。收起歌词后，歌词窗口会让出后方应用的触摸区域。")
                Text("本地内嵌歌词：能识别重复时间戳时分开显示原文与译文；时间轴歌词显示当前带时间戳的行，无时间轴的作曲、编曲等夹杂行不会抢占当前歌词。无法可靠拆分时保留原样，不会为了配对而丢弃原文。")
                Text("设置与维护中可调整悬浮歌词字号、是否优先显示已识别的译文，以及下载目录、音质和歌词保存方式。悬浮歌词默认字号为 15.04sp。")
            }
        },
        confirmButton = { TextButton(onClick = onDismissRequest) { Text("知道了", color = Accent) } },
        containerColor = SurfaceColor,
    )
}

@Composable
internal fun ClearCacheConfirmationDialog(
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("清除临时缓存？", fontWeight = FontWeight.SemiBold) },
        text = { Text("将清理图片和临时缓存文件，不会删除歌曲文件、已保存歌单、本地曲库缓存或下载设置。") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("清除缓存", color = Accent) } },
        dismissButton = { TextButton(onClick = onDismissRequest) { Text("取消", color = SubInk) } },
        containerColor = SurfaceColor,
    )
}

@Composable
internal fun DownloadSiteSessionDialog(
    homeUrl: String,
    verificationCookieStatus: String,
    onDismissRequest: () -> Unit,
    onRetryCookieCheck: () -> Unit,
    onPageStarted: () -> Unit,
    onPageFinished: () -> Unit,
    onWebsiteDownload: (String, String, String, String, String) -> Unit,
) {
    Dialog(onDismissRequest = onDismissRequest) {
        Surface(
            modifier = Modifier.fillMaxWidth().height(560.dp),
            shape = RoundedCornerShape(24.dp),
            color = SurfaceColor,
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 18.dp, top = 10.dp, end = 10.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("下载站连接", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text("网页正常打开即可；应用会自动等待会话 Cookie", color = SubInk, fontSize = 11.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = onRetryCookieCheck) {
                            Text("重新检查", color = Accent)
                        }
                        TextButton(onClick = onDismissRequest) {
                            Text("关闭", color = SubInk)
                        }
                    }
                }
                Text(
                    verificationCookieStatus,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
                    color = if (verificationCookieStatus.startsWith("Cookie 已就绪")) Accent else SubInk,
                    fontSize = 11.sp,
                )
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { viewContext ->
                        WebView(viewContext).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            CookieManager.getInstance().setAcceptCookie(true)
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    return request.url.scheme?.lowercase() !in setOf("http", "https")
                                }

                                override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                                    onPageStarted()
                                }

                                override fun onPageFinished(view: WebView, url: String?) {
                                    onPageFinished()
                                }
                            }
                            setDownloadListener { url, userAgent, disposition, mimeType, _ ->
                                val referer = this.url ?: homeUrl
                                onWebsiteDownload(url, userAgent.orEmpty(), disposition, mimeType, referer)
                            }
                            loadUrl(homeUrl)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun DownloadSettingSwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = Ink)
            Text(summary, color = SubInk, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
