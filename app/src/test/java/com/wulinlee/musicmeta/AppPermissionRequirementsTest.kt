package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPermissionRequirementsTest {
    @Test
    fun audioPermissionUsesMediaAudioOnAndroid13AndNewer() {
        assertEquals(
            "android.permission.READ_EXTERNAL_STORAGE",
            runtimePermissionRequirements(32).audioReadPermission,
        )
        assertEquals(
            "android.permission.READ_MEDIA_AUDIO",
            runtimePermissionRequirements(33).audioReadPermission,
        )
        assertEquals(
            "android.permission.READ_MEDIA_AUDIO",
            runtimePermissionRequirements(34).audioReadPermission,
        )
    }

    @Test
    fun notificationPermissionIsRuntimeOnlyOnAndroid13AndNewer() {
        assertEquals(null, runtimePermissionRequirements(32).notificationsPermission)
        assertEquals(
            "android.permission.POST_NOTIFICATIONS",
            runtimePermissionRequirements(33).notificationsPermission,
        )
    }

    @Test
    fun permanentlyDeniedPermissionOpensAppSettingsAfterARequest() {
        assertFalse(shouldOpenAppPermissionSettings(false, false, false))
        assertFalse(shouldOpenAppPermissionSettings(false, true, true))
        assertTrue(shouldOpenAppPermissionSettings(false, true, false))
        assertFalse(shouldOpenAppPermissionSettings(true, true, false))
    }
}
