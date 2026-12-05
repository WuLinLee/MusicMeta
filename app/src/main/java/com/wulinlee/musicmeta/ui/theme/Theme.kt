package com.wulinlee.musicmeta.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Accent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Hairline
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Ink
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.OnPrimary
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.PageBackground
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Secondary
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SoftAccent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SurfaceColor

private val MusicMetaDarkColorScheme = darkColorScheme(
    primary = Accent,
    onPrimary = OnPrimary,
    primaryContainer = SoftAccent,
    onPrimaryContainer = Ink,
    secondary = Secondary,
    background = PageBackground,
    surface = SurfaceColor,
    onSurface = Ink,
    onSurfaceVariant = SubInk,
    outline = Hairline,
)

@Composable
internal fun MusicMetaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MusicMetaDarkColorScheme,
        typography = MusicMetaTypography,
        shapes = MusicMetaShapes,
        content = content,
    )
}
