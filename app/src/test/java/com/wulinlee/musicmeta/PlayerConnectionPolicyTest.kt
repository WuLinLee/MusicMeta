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
    fun localPlaybackLoadingFinishesForEveryReadyPlayingTerminalOrFailureSignal() {
        val mediaId = "local:content://media/42"
        val buffering = PlayerConnectionSnapshot(
            mediaId = mediaId,
            platform = "local",
            playbackState = Player.STATE_BUFFERING,
            isLoading = true,
        )
        assertFalse(shouldFinishLocalPlaybackLoading(buffering, mediaId))
        assertFalse(shouldFinishLocalPlaybackLoading(buffering.copy(mediaId = "local:other"), mediaId))

        assertTrue(shouldFinishLocalPlaybackLoading(buffering.copy(playbackState = Player.STATE_READY), mediaId))
        assertTrue(shouldFinishLocalPlaybackLoading(buffering.copy(isPlaying = true), mediaId))
        assertTrue(shouldFinishLocalPlaybackLoading(buffering.copy(playbackState = Player.STATE_ENDED), mediaId))
        assertFalse(shouldFinishLocalPlaybackLoading(buffering.copy(playbackState = Player.STATE_IDLE), mediaId))
        assertTrue(shouldFinishLocalPlaybackLoading(buffering.copy(playbackError = "permission denied"), mediaId))
        assertTrue(shouldFinishLocalPlaybackLoading(buffering.copy(failureKind = "LOCAL_FILE"), mediaId))
        assertTrue(
            shouldFinishLocalPlaybackLoading(
                buffering.copy(mediaId = null, failureSourceKey = mediaId, playbackError = "cannot read"),
                mediaId,
            ),
        )
    }

    @Test
    fun serviceShuffleTransitionReplacesStaleLocalLoadingUi() {
        val activeMediaId = "local:content://media/track-2"
        val shuffledMediaId = "local:content://media/track-5"
        val serviceSnapshot = PlayerConnectionSnapshot(
            isConnected = true,
            mediaId = shuffledMediaId,
            title = "第五首",
            artist = "本地艺人",
            platform = "local",
            playbackState = Player.STATE_BUFFERING,
            isLoading = true,
        )

        assertTrue(shouldAdoptServicePlaybackUi(serviceSnapshot, activeMediaId, pendingRequestMediaId = null))
        assertFalse(shouldAdoptServicePlaybackUi(serviceSnapshot, activeMediaId, pendingRequestMediaId = "local:requested"))
        assertFalse(shouldAdoptServicePlaybackUi(serviceSnapshot, shuffledMediaId, pendingRequestMediaId = null))
        assertFalse(
            shouldAdoptServicePlaybackUi(
                serviceSnapshot.copy(playbackState = Player.STATE_IDLE),
                activeMediaId,
                pendingRequestMediaId = null,
            ),
        )
        assertFalse(
            shouldAdoptServicePlaybackUi(
                serviceSnapshot.copy(isConnected = false),
                activeMediaId,
                pendingRequestMediaId = null,
            ),
        )
    }

    @Test
    fun queuedNextAtLastPhysicalIndexRemainsAvailableInShuffleMode() {
        assertFalse(shouldUseQueuedNext(mediaItemCount = 4, currentIndex = 3, shuffleEnabled = false))
        assertTrue(shouldUseQueuedNext(mediaItemCount = 4, currentIndex = 3, shuffleEnabled = true))
        assertFalse(shouldUseQueuedNext(mediaItemCount = 1, currentIndex = 0, shuffleEnabled = true))
        assertFalse(shouldUseQueuedNext(mediaItemCount = 4, currentIndex = 4, shuffleEnabled = true))
        assertFalse(shouldUseQueuedPrevious(mediaItemCount = 4, currentIndex = 0, shuffleEnabled = false))
        assertTrue(shouldUseQueuedPrevious(mediaItemCount = 4, currentIndex = 0, shuffleEnabled = true))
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
