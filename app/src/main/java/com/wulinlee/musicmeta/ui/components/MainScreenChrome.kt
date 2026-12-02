package com.wulinlee.musicmeta.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wulinlee.musicmeta.ErrorReportGlyph
import com.wulinlee.musicmeta.EnterGlyph
import com.wulinlee.musicmeta.FloatingWindowGlyph
import com.wulinlee.musicmeta.HomeGlyph
import com.wulinlee.musicmeta.PageArrowGlyph
import com.wulinlee.musicmeta.R
import com.wulinlee.musicmeta.SettingsGlyph
import com.wulinlee.musicmeta.WebpageGlyph
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Accent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Hairline
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Ink
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.PageBackground
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SoftAccent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SurfaceColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainScreenTopBar(
    errorReportContentDescription: String,
    floatingOverlayEnabled: Boolean,
    busy: Boolean,
    onCopyErrorReport: () -> Unit,
    onOpenDownloadSiteSession: () -> Unit,
    onToggleFloatingOverlay: () -> Unit,
    onOpenDownloadSettings: () -> Unit,
) {
    CenterAlignedTopAppBar(
        navigationIcon = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                IconButton(
                    onClick = onCopyErrorReport,
                    enabled = true,
                    modifier = Modifier.padding(start = 4.dp).size(38.dp).semantics {
                        contentDescription = errorReportContentDescription
                    },
                ) {
                    ErrorReportGlyph(enabled = true)
                }
                IconButton(
                    onClick = onOpenDownloadSiteSession,
                    modifier = Modifier.size(38.dp).semantics { contentDescription = "打开下载站页面" },
                ) { WebpageGlyph() }
            }
        },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.musicmeta_cover),
                    contentDescription = "音笺应用图标",
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(9.dp)),
                    contentScale = ContentScale.Crop,
                )
                Column(horizontalAlignment = Alignment.Start) {
                    Text("音笺", fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                    Text("MUSIC META", color = SubInk, fontSize = 9.sp, letterSpacing = 2.sp)
                }
            }
        },
        actions = {
            IconButton(
                onClick = onToggleFloatingOverlay,
                modifier = Modifier.size(38.dp).semantics {
                    contentDescription = if (floatingOverlayEnabled) "关闭跨应用悬浮窗" else "开启跨应用悬浮窗"
                },
            ) { FloatingWindowGlyph(enabled = floatingOverlayEnabled) }
            IconButton(
                onClick = onOpenDownloadSettings,
                enabled = !busy,
                modifier = Modifier.size(38.dp).semantics { contentDescription = "设置与维护" },
            ) { SettingsGlyph() }
        },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = PageBackground,
            titleContentColor = Ink,
        ),
    )
}

@Composable
internal fun MainScreenBottomBar(
    hasPlaylist: Boolean,
    inputMode: String,
    pageItemCount: Int,
    pageCount: Int,
    currentPage: Int,
    pageSize: Int,
    jumpPageInput: String,
    jumpFieldFocused: Boolean,
    busy: Boolean,
    status: String,
    onPageRequest: (Int) -> Unit,
    onPageSizeChange: (Int) -> Unit,
    onJumpPageInputChange: (String) -> Unit,
    onJumpFieldFocusChange: (Boolean) -> Unit,
    onJumpPageFromIme: () -> Unit,
    onJumpPageFromButton: () -> Unit,
    onBackToTop: () -> Unit,
) {
    Surface(color = SurfaceColor, shadowElevation = 3.dp) {
        Column(Modifier.fillMaxWidth()) {
            if ((hasPlaylist || inputMode == "local") && pageItemCount > 0) {
                if (pageCount > 1) {
                    val footerPageNumbers = if (pageCount <= 7) {
                        (1..pageCount).toList()
                    } else {
                        buildList {
                            add(1)
                            if (currentPage > 3) add(-1)
                            val windowStart = if (currentPage <= 3) 2 else maxOf(2, currentPage - 1)
                            val windowEnd = if (currentPage <= 3) 5 else minOf(pageCount - 1, currentPage + 2)
                            for (number in windowStart..windowEnd) if (number !in this) add(number)
                            if (currentPage < pageCount - 2) add(-1)
                            if (pageCount !in this) add(pageCount)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        IconButton(
                            onClick = { onPageRequest(currentPage - 1) },
                            enabled = !busy && currentPage > 1,
                            modifier = Modifier.size(28.dp).semantics { contentDescription = "上一页" },
                        ) {
                            PageArrowGlyph(pointsLeft = true, tint = if (!busy && currentPage > 1) Ink else SubInk)
                        }
                        Row(
                            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            footerPageNumbers.forEach { number ->
                                if (number == -1) {
                                    Text("…", color = SubInk, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 1.dp))
                                } else {
                                    TextButton(
                                        onClick = { onPageRequest(number) },
                                        enabled = !busy && number != currentPage,
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                    ) {
                                        Text(
                                            number.toString(),
                                            color = if (number == currentPage) Accent else Ink,
                                            fontWeight = if (number == currentPage) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 10.sp,
                                        )
                                    }
                                }
                            }
                        }
                        IconButton(
                            onClick = { onPageRequest(currentPage + 1) },
                            enabled = !busy && currentPage < pageCount,
                            modifier = Modifier.size(28.dp).semantics { contentDescription = "下一页" },
                        ) {
                            PageArrowGlyph(pointsLeft = false, tint = if (!busy && currentPage < pageCount) Ink else SubInk)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text("每页", color = SubInk, fontSize = 9.sp)
                    Text(
                        currentPage.toString() + "/" + pageCount + "页",
                        modifier = Modifier.padding(start = 3.dp, end = 2.dp),
                        color = Accent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    listOf(25, 50, 100).forEach { count ->
                        TextButton(
                            onClick = { onPageSizeChange(count) },
                            enabled = !busy,
                            contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp),
                        ) {
                            Text(
                                count.toString(),
                                color = if (pageSize == count) Accent else Ink,
                                fontSize = 10.sp,
                                fontWeight = if (pageSize == count) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .width(48.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(PageBackground)
                            .border(
                                width = 1.dp,
                                color = if (jumpFieldFocused) Accent else Hairline,
                                shape = RoundedCornerShape(7.dp),
                            )
                            .padding(horizontal = 4.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicTextField(
                            value = jumpPageInput,
                            onValueChange = onJumpPageInputChange,
                            modifier = Modifier.fillMaxWidth().onFocusChanged { onJumpFieldFocusChange(it.isFocused) },
                            singleLine = true,
                            textStyle = TextStyle(color = Ink, fontSize = 11.sp, textAlign = TextAlign.Center),
                            cursorBrush = SolidColor(Accent),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { onJumpPageFromIme() }),
                            enabled = !busy && pageCount > 1,
                            decorationBox = { innerTextField ->
                                Box(contentAlignment = Alignment.Center) {
                                    if (jumpPageInput.isEmpty()) Text("页", color = SubInk, fontSize = 9.sp)
                                    innerTextField()
                                }
                            },
                        )
                    }
                    IconButton(
                        onClick = onJumpPageFromButton,
                        enabled = !busy && pageCount > 1,
                        modifier = Modifier.size(28.dp).semantics { contentDescription = "跳转到页码" },
                    ) {
                        EnterGlyph()
                    }
                    IconButton(
                        onClick = onBackToTop,
                        modifier = Modifier.size(28.dp).semantics { contentDescription = "回到顶部" },
                    ) { HomeGlyph() }
                }
            }
            if ((!hasPlaylist && inputMode != "local") || pageItemCount <= 0) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(25.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                ) {
                    IconButton(
                        onClick = onBackToTop,
                        modifier = Modifier.size(28.dp).semantics { contentDescription = "回到顶部" },
                    ) { HomeGlyph() }
                }
            }
            if (busy) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = Accent,
                    trackColor = SoftAccent,
                )
            }
            Text(
                text = status,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 1.dp),
                color = SubInk,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
