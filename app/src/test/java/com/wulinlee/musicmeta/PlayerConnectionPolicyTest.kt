package com.wulinlee.musicmeta

import androidx.media3.common.Player
import androidx.media3.session.SessionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerConnectionPolicyTest {
    @Test
    fun repeatModeKeepsRandomSelectionOutsideExoPlayerShuffle() {
        assertEquals(Player.REPEAT_MODE_OFF, musicMetaRepeatMode(0))
        assertEquals(Player.REPEAT_MODE_OFF, musicMetaRepeatMode(1))
        assertEquals(Player.REPEAT_MODE_ONE, musicMetaRepeatMode(2))
        assertEquals(Player.REPEAT_MODE_OFF, musicMetaRepeatMode(-1))
    }

    @Test
    fun shuffleFlagMapsOnlyTheApplicationShuffleMode() {
        assertFalse(musicMetaShuffleModeEnabled(0))
        assertTrue(musicMetaShuffleModeEnabled(1))
        assertFalse(musicMetaShuffleModeEnabled(2))
        assertFalse(musicMetaShuffleModeEnabled(-1))
    }

    @Test
    fun rejectedQueueCommandsHaveActionableFailureMessages() {
        assertTrue(
            sessionCommandResultFailureMessage(SessionResult.RESULT_ERROR_BAD_VALUE)
                .contains("媒体地址或播放队列参数无效"),
        )
        assertTrue(
            sessionCommandResultFailureMessage(SessionResult.RESULT_ERROR_PERMISSION_DENIED)
                .contains("操作权限"),
        )
        assertTrue(
            sessionCommandResultFailureMessage(SessionResult.RESULT_ERROR_NOT_SUPPORTED)
                .contains("不支持"),
        )
    }

    @Test
    fun playbackRestorationRequiresConnectedNonIdleMediaWithPlatformIdentity() {
        assertFalse(shouldRestorePlaybackUi(PlayerConnectionSnapshot()))

        val valid = PlayerConnectionSnapshot(
            isConnected = true,
            mediaId = "gd:qq:12345",
            platform = "gd:qq",
            playbackState = Player.STATE_READY,
        )
        assertTrue(shouldRestorePlaybackUi(valid))

        assertFalse(shouldRestorePlaybackUi(valid.copy(isConnected = false)))
        assertFalse(shouldRestorePlaybackUi(valid.copy(mediaId = null)))
        assertFalse(shouldRestorePlaybackUi(valid.copy(platform = "")))
        assertFalse(shouldRestorePlaybackUi(valid.copy(playbackState = Player.STATE_IDLE)))
    }
}
