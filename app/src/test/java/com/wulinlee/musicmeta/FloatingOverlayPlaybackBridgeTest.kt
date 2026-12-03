package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingOverlayPlaybackBridgeTest {
    @Test
    fun playbackGenerationDistinguishesAReplayOfTheSameMediaItem() {
        assertEquals("gd:qq:123#4", floatingPlaybackInstanceId("gd:qq:123", 4L))
        assertNotEquals(
            floatingPlaybackInstanceId("gd:qq:123", 4L),
            floatingPlaybackInstanceId("gd:qq:123", 5L),
        )
    }

    @Test
    fun acceptsProgressOnlyForTheCurrentMediaItem() {
        assertTrue(shouldApplyOverlayProgress("gd:qq:123", "gd:qq:123"))
        assertFalse(shouldApplyOverlayProgress("gd:qq:123", "gd:qq:456"))
        assertFalse(shouldApplyOverlayProgress("", "gd:qq:123"))
        assertFalse(shouldApplyOverlayProgress("local:content://song/1", ""))
    }
}
