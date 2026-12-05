package com.wulinlee.musicmeta.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight

/** Keep Material 3's type scale while strengthening title hierarchy and reading contrast. */
private val DefaultMusicMetaTypography = Typography()

internal val MusicMetaTypography = DefaultMusicMetaTypography.copy(
    headlineSmall = DefaultMusicMetaTypography.headlineSmall.copy(
        fontWeight = FontWeight.SemiBold,
    ),
    titleLarge = DefaultMusicMetaTypography.titleLarge.copy(
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = DefaultMusicMetaTypography.titleMedium.copy(
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = DefaultMusicMetaTypography.bodyLarge.copy(
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = DefaultMusicMetaTypography.bodyMedium.copy(
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = DefaultMusicMetaTypography.labelLarge.copy(
        fontWeight = FontWeight.SemiBold,
    ),
)
