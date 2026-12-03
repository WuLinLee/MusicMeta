/** Distinguishes replays of the same media ID without changing the Media3 queue key. */
internal fun floatingPlaybackInstanceId(mediaId: String, playbackGeneration: Long): String =
    "$mediaId#$playbackGeneration"

package com.wulinlee.musicmeta

/** Discards delayed progress intents from an earlier MediaController media item. */
internal fun shouldApplyOverlayProgress(
    currentMediaId: String,
    incomingMediaId: String,
): Boolean = currentMediaId.isNotBlank() && currentMediaId == incomingMediaId
