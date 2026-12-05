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
    fun systemManagedPermissionsOnlyShowWhenDeclaredAndSupportedByAndroidVersion() {
        val declared = setOf(
            "android.permission.INTERNET",
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
            "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
            "android.permission.CAMERA",
        )

        val android13 = systemManagedPermissionRequirements(declared, 33)
        assertEquals(
            listOf("android.permission.INTERNET", "android.permission.FOREGROUND_SERVICE"),
            android13.map { it.permissionName },
        )

        val android14 = systemManagedPermissionRequirements(declared, 34)
        assertEquals(
            listOf(
                "android.permission.INTERNET",
                "android.permission.FOREGROUND_SERVICE",
                "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
                "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
            ),
            android14.map { it.permissionName },
        )
        assertTrue(android14.none { it.permissionName == "android.permission.CAMERA" })
    }

    @Test
    fun permanentlyDeniedPermissionOpensAppSettingsAfterARequest() {
        assertFalse(shouldOpenAppPermissionSettings(false, false, false))
        assertFalse(shouldOpenAppPermissionSettings(false, true, true))
        assertTrue(shouldOpenAppPermissionSettings(false, true, false))
        assertFalse(shouldOpenAppPermissionSettings(true, true, false))
    }
}
