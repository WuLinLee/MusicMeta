package com.wulinlee.musicmeta

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingOverlayPlaybackBridgeTest {
    @Test
    fun acceptsProgressOnlyForTheCurrentMediaItem() {
        assertTrue(shouldApplyOverlayProgress("gd:qq:123", "gd:qq:123"))
        assertFalse(shouldApplyOverlayProgress("gd:qq:123", "gd:qq:456"))
        assertFalse(shouldApplyOverlayProgress("", "gd:qq:123"))
        assertFalse(shouldApplyOverlayProgress("local:content://song/1", ""))
    }
}
