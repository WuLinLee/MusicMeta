package com.wulinlee.musicmeta

/** Human-readable label shared by the Media3 notification action and overlay settings. */
internal fun overlayToggleLabel(overlayEnabled: Boolean): String =
    if (overlayEnabled) "关闭悬浮窗" else "开启悬浮窗"

/** Distinguishes replays of the same media ID without changing the Media3 queue key. */
internal fun floatingPlaybackInstanceId(mediaId: String, playbackGeneration: Long): String =
    "$mediaId#$playbackGeneration"

/** Discards delayed progress intents from an earlier MediaController media item. */
internal fun shouldApplyOverlayProgress(
    currentMediaId: String,
    incomingMediaId: String,
): Boolean = currentMediaId.isNotBlank() && currentMediaId == incomingMediaId
