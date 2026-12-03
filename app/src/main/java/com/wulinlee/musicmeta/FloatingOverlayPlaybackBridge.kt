package com.wulinlee.musicmeta

/** Discards delayed progress intents from an earlier MediaController media item. */
internal fun shouldApplyOverlayProgress(
    currentMediaId: String,
    incomingMediaId: String,
): Boolean = currentMediaId.isNotBlank() && currentMediaId == incomingMediaId
